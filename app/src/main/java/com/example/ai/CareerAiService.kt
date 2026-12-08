package com.example.ai

import android.util.Log
import com.example.data.GitHubRepoDto
import com.example.model.CareerProfile
import com.example.model.ExtractedResumeData
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONArray
import org.json.JSONObject

private const val TAG = "CareerAiService"
private const val PRIMARY_MODEL = "gemini-4-hydrogen"
private const val FALLBACK_MODEL = "gemini-3.5-flash-lite"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

data class AtsAuditAiResult(
    val atsScore: Int,
    val summary: String,
    val matchedKeywords: List<String>,
    val missingKeywords: List<String>,
    val strengths: List<String>,
    val improvements: List<String>
)

data class GeneratedRoadmapItem(
    val title: String,
    val description: String,
    val category: String,
    val phase: String,
    val priority: Int,
    val resourceUrl: String
)

data class GeneratedInterviewQuestion(
    val question: String,
    val difficulty: String,
    val evaluationCriteria: List<String>,
    val hint: String
)

data class InterviewEvaluationAiResult(
    val score: Int,
    val feedbackSummary: String,
    val strengths: List<String>,
    val gaps: List<String>,
    val improvedOutline: String
)

data class GitHubPortfolioReviewResult(
    val readinessSummary: String,
    val strengths: List<String>,
    val actionItems: List<String>,
    val suggestedOpenSourceTopics: List<String>
)

class CareerAiService {

    private val careerSystemInstruction = content {
        text(
            "You are a rigorous principal software engineer and technical career coach. " +
                "Base every assessment strictly on the user's provided data. " +
                "Never invent candidate credentials, employment history, or metrics that are not present in the input. " +
                "Be concise, specific, explainable, and actionable."
        )
    }

    // --- SCHEMAS ---
    private val atsAuditSchema = Schema.obj(
        properties = mapOf(
            "atsScore" to Schema.integer(description = "Objective ATS alignment score from 0 to 100 based strictly on resume text vs target role"),
            "summary" to Schema.string(description = "2-3 sentence explainable executive summary of ATS readiness"),
            "matchedKeywords" to Schema.array(items = Schema.string(), description = "Concrete technical keywords explicitly found in the resume text"),
            "missingKeywords" to Schema.array(items = Schema.string(), description = "High-impact missing skills/keywords relevant to the target role"),
            "strengths" to Schema.array(items = Schema.string(), description = "3-5 concrete strengths grounded in the actual resume text"),
            "improvements" to Schema.array(items = Schema.string(), description = "4-6 specific, actionable rewrite recommendations")
        )
    )

    private val roadmapSchema = Schema.obj(
        properties = mapOf(
            "steps" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "title" to Schema.string(description = "Actionable milestone title under 100 characters"),
                        "description" to Schema.string(description = "Specific deliverable and learning steps"),
                        "category" to Schema.string(description = "Technical domain category (e.g., Architecture, Testing, Open Source)"),
                        "phase" to Schema.enumeration(
                            values = listOf("Foundations", "Core Build", "Portfolio", "Interview Ready"),
                            description = "Roadmap progression phase"
                        ),
                        "priority" to Schema.integer(description = "Priority 1 (highest) to 5"),
                        "resourceUrl" to Schema.string(description = "Official documentation or real open-source GitHub repository URL")
                    )
                ),
                description = "5 to 6 prioritized career milestones tailored to close skill gaps"
            )
        )
    )

    private val interviewQuestionSchema = Schema.obj(
        properties = mapOf(
            "question" to Schema.string(description = "Realistic technical or behavioral interview question"),
            "difficulty" to Schema.enumeration(values = listOf("Entry", "Mid-Level", "Senior"), description = "Difficulty tier"),
            "evaluationCriteria" to Schema.array(items = Schema.string(), description = "3-4 concrete rubric points interviewers look for"),
            "hint" to Schema.string(description = "Helpful structured hint without giving away the full answer")
        )
    )

    private val interviewEvaluationSchema = Schema.obj(
        properties = mapOf(
            "score" to Schema.integer(description = "Honest score from 0 to 100 based on technical accuracy, depth, and clarity"),
            "feedbackSummary" to Schema.string(description = "Clear explanation of the score and overall performance"),
            "strengths" to Schema.array(items = Schema.string(), description = "Specific strong points in the candidate's answer"),
            "gaps" to Schema.array(items = Schema.string(), description = "Specific missing concepts, inaccuracies, or depth gaps"),
            "improvedOutline" to Schema.string(description = "Concise high-scoring answer structure for the candidate to study")
        )
    )

    private val githubReviewSchema = Schema.obj(
        properties = mapOf(
            "readinessSummary" to Schema.string(description = "Honest 2-3 sentence assessment of portfolio alignment with target role"),
            "strengths" to Schema.array(items = Schema.string(), description = "Verified strengths observed in the listed repositories"),
            "actionItems" to Schema.array(items = Schema.string(), description = "Concrete improvements for READMEs, testing, architecture, or open-source contributions"),
            "suggestedOpenSourceTopics" to Schema.array(items = Schema.string(), description = "3-5 GitHub search topics worth exploring or contributing to")
        )
    )

    // --- LAZY PRIMARY & FALLBACK MODELS ---
    private fun createStructuredModel(
        modelName: String,
        level: ThinkingLevel,
        schema: Schema,
        maxTokens: Int = 4096
    ): GenerativeModel = Firebase.ai.generativeModel(
        modelName = modelName,
        systemInstruction = careerSystemInstruction,
        generationConfig = generationConfig {
            responseMimeType = "application/json"
            responseSchema = schema
            maxOutputTokens = maxTokens
            thinkingConfig = thinkingConfig {
                thinkingLevel = level
            }
        }
    )

    private val primaryAtsModel by lazy { createStructuredModel(PRIMARY_MODEL, ThinkingLevel.LOW, atsAuditSchema) }
    private val fallbackAtsModel by lazy { createStructuredModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL, atsAuditSchema) }

    private val primaryRoadmapModel by lazy { createStructuredModel(PRIMARY_MODEL, ThinkingLevel.LOW, roadmapSchema, 6144) }
    private val fallbackRoadmapModel by lazy { createStructuredModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL, roadmapSchema, 6144) }

    private val primaryQuestionModel by lazy { createStructuredModel(PRIMARY_MODEL, ThinkingLevel.LOW, interviewQuestionSchema) }
    private val fallbackQuestionModel by lazy { createStructuredModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL, interviewQuestionSchema) }

    private val primaryEvalModel by lazy { createStructuredModel(PRIMARY_MODEL, ThinkingLevel.LOW, interviewEvaluationSchema) }
    private val fallbackEvalModel by lazy { createStructuredModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL, interviewEvaluationSchema) }

    private val primaryGithubModel by lazy { createStructuredModel(PRIMARY_MODEL, ThinkingLevel.LOW, githubReviewSchema) }
    private val fallbackGithubModel by lazy { createStructuredModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL, githubReviewSchema) }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun streamStructuredJson(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        prompt: String
    ): JSONObject {
        val rawJson = try {
            withTimeout(PRIMARY_TIMEOUT_MS) {
                collectStream(primary, prompt)
            }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back to $FALLBACK_MODEL", e)
            withTimeout(FALLBACK_TIMEOUT_MS) { collectStream(fallback, prompt) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model hit transient error; falling back to $FALLBACK_MODEL", e)
            withTimeout(FALLBACK_TIMEOUT_MS) { collectStream(fallback, prompt) }
        }

        if (rawJson.isBlank()) {
            throw IllegalStateException("AI model returned an empty response.")
        }
        return JSONObject(rawJson)
    }

    private suspend fun collectStream(model: GenerativeModel, prompt: String): String {
        val buffer = StringBuilder()
        model.generateContentStream(prompt).collect { chunk ->
            val delta = chunk.text
            if (!delta.isNullOrEmpty()) {
                buffer.append(delta)
            }
        }
        return buffer.toString()
    }

    private fun JSONArray?.toCleanList(limit: Int): List<String> {
        if (this == null) return emptyList()
        return (0 until length())
            .mapNotNull { idx -> optString(idx).trim().takeIf { it.isNotBlank() } }
            .distinct()
            .take(limit)
    }

    // --- 1. RESUME ATS AUDIT ---
    suspend fun auditResumeAts(
        extracted: ExtractedResumeData,
        targetRole: String,
        calibratedSkills: List<String>
    ): AtsAuditAiResult {
        val truncatedText = extracted.rawText.take(12_000)
        val prompt = buildString {
            appendLine("Perform a strict, realistic ATS (Applicant Tracking System) resume audit.")
            appendLine("Target Role: $targetRole")
            appendLine("Candidate Calibrated Skills: ${calibratedSkills.joinToString(", ").ifBlank { "None listed" }}")
            appendLine("Extracted Word Count: ${extracted.wordCount}")
            appendLine("Detected Sections: ${extracted.detectedSections.joinToString(", ").ifBlank { "None detected" }}")
            appendLine("Detected Contact Email: ${extracted.detectedEmail}")
            appendLine()
            appendLine("ACTUAL EXTRACTED RESUME TEXT (evaluate ONLY what is present here; never invent experience or skills):")
            appendLine(truncatedText)
        }

        val json = streamStructuredJson(primaryAtsModel, fallbackAtsModel, prompt)
        return AtsAuditAiResult(
            atsScore = json.optInt("atsScore", 0).coerceIn(0, 100),
            summary = json.optString("summary", "Audit completed.").trim(),
            matchedKeywords = json.optJSONArray("matchedKeywords").toCleanList(30),
            missingKeywords = json.optJSONArray("missingKeywords").toCleanList(25),
            strengths = json.optJSONArray("strengths").toCleanList(10),
            improvements = json.optJSONArray("improvements").toCleanList(10)
        )
    }

    // --- 2. CAREER ROADMAP GENERATOR ---
    suspend fun generateRoadmap(
        profile: CareerProfile,
        existingStepTitles: List<String>
    ): List<GeneratedRoadmapItem> {
        val skillsSummary = profile.parsedSkills()
            .joinToString(", ") { "${it.name} (${it.level.label})" }
            .ifBlank { "None calibrated yet" }

        val prompt = buildString {
            appendLine("Create 5 high-impact, practical career roadmap milestones to help this developer reach their target role.")
            appendLine("Current Stage: ${profile.currentStatus}")
            appendLine("Target Role: ${profile.targetRole}")
            appendLine("Experience Years: ${profile.experienceYears}")
            appendLine("Current Skills: $skillsSummary")
            if (profile.bio.isNotBlank()) appendLine("Career Bio: ${profile.bio}")
            if (profile.githubUsername.isNotBlank()) appendLine("Connected GitHub: github.com/${profile.githubUsername}")
            if (existingStepTitles.isNotEmpty()) {
                appendLine("Already in Roadmap (do NOT duplicate these): ${existingStepTitles.joinToString("; ")}")
            }
            appendLine("Include real, well-known official docs or open-source GitHub repo URLs (such as https://github.com/android/nowinandroid, https://developer.android.com, https://github.com/...) where helpful.")
        }

        val json = streamStructuredJson(primaryRoadmapModel, fallbackRoadmapModel, prompt)
        val stepsArray = json.optJSONArray("steps") ?: return emptyList()
        return (0 until stepsArray.length()).mapNotNull { idx ->
            val obj = stepsArray.optJSONObject(idx) ?: return@mapNotNull null
            val title = obj.optString("title").trim()
            if (title.isBlank()) return@mapNotNull null
            GeneratedRoadmapItem(
                title = title.take(140),
                description = obj.optString("description").trim().take(1000),
                category = obj.optString("category", "Engineering").trim().ifBlank { "Engineering" }.take(60),
                phase = obj.optString("phase", "Core Build").trim().ifBlank { "Core Build" }.take(40),
                priority = obj.optInt("priority", idx + 1).coerceIn(1, 5),
                resourceUrl = obj.optString("resourceUrl", "").trim().take(400)
            )
        }
    }

    // --- 3. INTERVIEW QUESTION GENERATOR ---
    suspend fun generateInterviewQuestion(
        topic: String,
        targetRole: String,
        experienceYears: Int,
        previousQuestions: List<String>
    ): GeneratedInterviewQuestion {
        val prompt = buildString {
            appendLine("Generate one realistic engineering interview question.")
            appendLine("Topic: $topic")
            appendLine("Target Role: $targetRole")
            appendLine("Candidate Experience: $experienceYears years")
            if (previousQuestions.isNotEmpty()) {
                appendLine("Avoid repeating these recent questions: ${previousQuestions.take(5).joinToString(" | ")}")
            }
        }

        val json = streamStructuredJson(primaryQuestionModel, fallbackQuestionModel, prompt)
        return GeneratedInterviewQuestion(
            question = json.optString("question").trim().ifBlank { "Explain how you design maintainable software architecture." },
            difficulty = json.optString("difficulty", "Mid-Level").trim(),
            evaluationCriteria = json.optJSONArray("evaluationCriteria").toCleanList(5),
            hint = json.optString("hint").trim()
        )
    }

    // --- 4. INTERVIEW ANSWER EVALUATION ---
    suspend fun evaluateInterviewAnswer(
        topic: String,
        targetRole: String,
        question: String,
        userAnswer: String
    ): InterviewEvaluationAiResult {
        val prompt = buildString {
            appendLine("Evaluate this candidate's interview answer objectively and honestly.")
            appendLine("Topic: $topic | Target Role: $targetRole")
            appendLine("Question: $question")
            appendLine("Candidate Answer: ${userAnswer.take(5500)}")
            appendLine("Score strictly on technical accuracy, completeness, trade-off awareness, and clarity.")
        }

        val json = streamStructuredJson(primaryEvalModel, fallbackEvalModel, prompt)
        return InterviewEvaluationAiResult(
            score = json.optInt("score", 0).coerceIn(0, 100),
            feedbackSummary = json.optString("feedbackSummary", "Evaluation completed.").trim(),
            strengths = json.optJSONArray("strengths").toCleanList(6),
            gaps = json.optJSONArray("gaps").toCleanList(6),
            improvedOutline = json.optString("improvedOutline").trim()
        )
    }

    // --- 5. GITHUB OPEN-SOURCE PORTFOLIO REVIEW ---
    suspend fun reviewGitHubPortfolio(
        username: String,
        targetRole: String,
        repos: List<GitHubRepoDto>
    ): GitHubPortfolioReviewResult {
        val repoSummary = repos.take(15).joinToString("\n") { repo ->
            "- ${repo.fullName} | lang=${repo.language ?: "Unknown"} | stars=${repo.stargazersCount} | forks=${repo.forksCount} | fork=${repo.fork} | desc=${repo.description.orEmpty().take(120)}"
        }
        val prompt = buildString {
            appendLine("Analyze this developer's REAL public GitHub repositories for portfolio readiness toward their target role.")
            appendLine("GitHub Username: $username")
            appendLine("Target Role: $targetRole")
            appendLine("Public Repositories (${repos.size} fetched):")
            appendLine(repoSummary.ifBlank { "No public repositories found." })
            appendLine("Base all observations strictly on the repositories listed above. Do not fabricate metrics or repos.")
        }

        val json = streamStructuredJson(primaryGithubModel, fallbackGithubModel, prompt)
        return GitHubPortfolioReviewResult(
            readinessSummary = json.optString("readinessSummary").trim(),
            strengths = json.optJSONArray("strengths").toCleanList(6),
            actionItems = json.optJSONArray("actionItems").toCleanList(6),
            suggestedOpenSourceTopics = json.optJSONArray("suggestedOpenSourceTopics").toCleanList(5)
        )
    }
}
