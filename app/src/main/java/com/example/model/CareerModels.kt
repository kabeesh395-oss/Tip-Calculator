package com.example.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

enum class SkillLevel(val label: String) {
    BEGINNER("Beginner"),
    INTERMEDIATE("Intermediate"),
    ADVANCED("Advanced"),
    EXPERT("Expert");

    companion object {
        fun fromRaw(raw: String): SkillLevel =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: INTERMEDIATE
    }
}

data class SkillItem(
    val name: String,
    val level: SkillLevel = SkillLevel.INTERMEDIATE
) {
    fun encode(): String = "${name.trim()}|${level.name}"

    companion object {
        fun decode(raw: String): SkillItem {
            val parts = raw.split("|", limit = 2)
            val skillName = parts.firstOrNull()?.trim().orEmpty()
            val skillLevel = parts.getOrNull(1)?.let { SkillLevel.fromRaw(it) } ?: SkillLevel.INTERMEDIATE
            return SkillItem(name = skillName, level = skillLevel)
        }
    }
}

enum class RoadmapStatus(val label: String) {
    NOT_STARTED("Not Started"),
    IN_PROGRESS("In Progress"),
    COMPLETED("Completed");

    fun next(): RoadmapStatus = when (this) {
        NOT_STARTED -> IN_PROGRESS
        IN_PROGRESS -> COMPLETED
        COMPLETED -> NOT_STARTED
    }

    companion object {
        fun fromRaw(raw: String): RoadmapStatus =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: NOT_STARTED
    }
}

enum class RepoStudyStatus(val label: String) {
    SAVED("Saved"),
    STUDYING("Studying"),
    CONTRIBUTED("Contributed");

    fun next(): RepoStudyStatus = when (this) {
        SAVED -> STUDYING
        STUDYING -> CONTRIBUTED
        CONTRIBUTED -> SAVED
    }

    companion object {
        fun fromRaw(raw: String): RepoStudyStatus =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: SAVED
    }
}

@Keep
@IgnoreExtraProperties
data class CareerProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val currentStatus: String = "Software Developer",
    val targetRole: String = "Android / Mobile Engineer",
    val experienceYears: Int = 0,
    val bio: String = "",
    val githubUsername: String = "",
    val skills: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun parsedSkills(): List<SkillItem> =
        skills.map { SkillItem.decode(it) }.filter { it.name.isNotBlank() }
}

@Keep
@IgnoreExtraProperties
data class RoadmapStep(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val description: String = "",
    val category: String = "",
    val phase: String = "Core Build",
    val status: String = RoadmapStatus.NOT_STARTED.name,
    val priority: Int = 2,
    val resourceUrl: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun statusEnum(): RoadmapStatus = RoadmapStatus.fromRaw(status)
}

@Keep
@IgnoreExtraProperties
data class ResumeAuditRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val fileName: String = "",
    val targetRole: String = "",
    val wordCount: Int = 0,
    val atsScore: Int = 0,
    val summary: String = "",
    val extractedEmail: String = "Not detected",
    val extractedLinks: List<String> = emptyList(),
    val matchedKeywords: List<String> = emptyList(),
    val missingKeywords: List<String> = emptyList(),
    val strengths: List<String> = emptyList(),
    val improvements: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class SavedRepo(
    @DocumentId val id: String = "",
    val userId: String = "",
    val githubRepoId: Long = 0L,
    val fullName: String = "",
    val description: String = "",
    val language: String = "",
    val stars: Int = 0,
    val forks: Int = 0,
    val htmlUrl: String = "",
    val studyStatus: String = RepoStudyStatus.SAVED.name,
    val notes: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun studyStatusEnum(): RepoStudyStatus = RepoStudyStatus.fromRaw(studyStatus)
}

@Keep
@IgnoreExtraProperties
data class InterviewSession(
    @DocumentId val id: String = "",
    val userId: String = "",
    val topic: String = "",
    val targetRole: String = "",
    val question: String = "",
    val userAnswer: String = "",
    val score: Int = 0,
    val feedbackSummary: String = "",
    val strengths: List<String> = emptyList(),
    val gaps: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

// Strict Resume Pipeline State Machine:
// NO_RESUME -> UPLOADING -> PARSING -> PARSED -> ATS_READY -> AUDITED
// Failure path: PARSING -> PARSE_FAILED
data class ExtractedResumeData(
    val fileName: String,
    val rawText: String,
    val wordCount: Int,
    val detectedEmail: String,
    val detectedPhone: String,
    val detectedLinks: List<String>,
    val detectedSections: List<String>,
    val detectedSkills: List<String>
)

sealed interface ResumePipelineState {
    data object NoResume : ResumePipelineState
    data class Uploading(val fileName: String) : ResumePipelineState
    data class Parsing(val fileName: String) : ResumePipelineState
    data class ParseFailed(val fileName: String, val reason: String) : ResumePipelineState
    data class Parsed(val extracted: ExtractedResumeData) : ResumePipelineState
    data class AtsReady(val extracted: ExtractedResumeData, val auditing: Boolean = false) : ResumePipelineState
    data class Audited(val extracted: ExtractedResumeData, val audit: ResumeAuditRecord) : ResumePipelineState
}

data class CareerTargetPreset(
    val id: String,
    val title: String,
    val subtitle: String,
    val impactSummary: String,
    val recommendedSkills: List<SkillItem>,
    val githubSearchQuery: String
)

object CareerTargetPresets {
    val all: List<CareerTargetPreset> = listOf(
        CareerTargetPreset(
            id = "android_engineer",
            title = "Android / Mobile Engineer",
            subtitle = "Kotlin, Jetpack Compose, Architecture & Performance",
            impactSummary = "Updates your Career Target to Android / Mobile Engineer and merges core Android skills (Kotlin, Jetpack Compose, Coroutines, Material 3, Gradle) without removing existing skills or resume data.",
            recommendedSkills = listOf(
                SkillItem("Kotlin", SkillLevel.INTERMEDIATE),
                SkillItem("Jetpack Compose", SkillLevel.INTERMEDIATE),
                SkillItem("Coroutines & Flow", SkillLevel.INTERMEDIATE),
                SkillItem("Material Design 3", SkillLevel.INTERMEDIATE),
                SkillItem("Android Architecture", SkillLevel.BEGINNER)
            ),
            githubSearchQuery = "topic:jetpack-compose topic:android language:kotlin stars:>500"
        ),
        CareerTargetPreset(
            id = "fullstack_engineer",
            title = "Full-Stack Engineer",
            subtitle = "TypeScript, React, REST/GraphQL APIs & Databases",
            impactSummary = "Updates your Career Target to Full-Stack Engineer and merges core Full-Stack skills (TypeScript, React, Node.js, PostgreSQL, REST APIs) without overwriting unrelated profile or resume data.",
            recommendedSkills = listOf(
                SkillItem("TypeScript", SkillLevel.INTERMEDIATE),
                SkillItem("React", SkillLevel.INTERMEDIATE),
                SkillItem("Node.js", SkillLevel.INTERMEDIATE),
                SkillItem("PostgreSQL", SkillLevel.BEGINNER),
                SkillItem("REST APIs", SkillLevel.INTERMEDIATE)
            ),
            githubSearchQuery = "topic:fullstack OR topic:nextjs language:typescript stars:>1000"
        ),
        CareerTargetPreset(
            id = "ai_ml_engineer",
            title = "AI / Machine Learning Engineer",
            subtitle = "Python, PyTorch, LLMs, RAG & Evaluation Pipelines",
            impactSummary = "Updates your Career Target to AI / Machine Learning Engineer and merges core AI/ML skills (Python, PyTorch, LLM Engineering, Vector Search, Model Evaluation) while preserving existing data.",
            recommendedSkills = listOf(
                SkillItem("Python", SkillLevel.INTERMEDIATE),
                SkillItem("PyTorch", SkillLevel.BEGINNER),
                SkillItem("LLM Engineering", SkillLevel.BEGINNER),
                SkillItem("Data Structures", SkillLevel.INTERMEDIATE),
                SkillItem("Model Evaluation", SkillLevel.BEGINNER)
            ),
            githubSearchQuery = "topic:machine-learning OR topic:llm language:python stars:>2000"
        ),
        CareerTargetPreset(
            id = "backend_cloud_engineer",
            title = "Backend / Cloud Engineer",
            subtitle = "Distributed Systems, Go/Java/Kotlin, Docker & Kubernetes",
            impactSummary = "Updates your Career Target to Backend / Cloud Engineer and merges core backend skills (Distributed Systems, SQL, Docker, CI/CD, API Security) without deleting existing entries.",
            recommendedSkills = listOf(
                SkillItem("Distributed Systems", SkillLevel.BEGINNER),
                SkillItem("SQL & Indexing", SkillLevel.INTERMEDIATE),
                SkillItem("Docker", SkillLevel.INTERMEDIATE),
                SkillItem("API Security", SkillLevel.BEGINNER),
                SkillItem("CI/CD Pipelines", SkillLevel.BEGINNER)
            ),
            githubSearchQuery = "topic:distributed-systems OR topic:backend stars:>1500"
        ),
        CareerTargetPreset(
            id = "open_source_builder",
            title = "Open-Source Developer",
            subtitle = "Git Workflows, Architecture Docs, Testing & Good First Issues",
            impactSummary = "Updates your Career Target to Open-Source Developer and merges core OSS skills (Git & PR Reviews, Unit Testing, Technical Docs, Static Analysis) while preserving all other records.",
            recommendedSkills = listOf(
                SkillItem("Git & PR Workflows", SkillLevel.INTERMEDIATE),
                SkillItem("Unit & Integration Testing", SkillLevel.INTERMEDIATE),
                SkillItem("Technical Documentation", SkillLevel.INTERMEDIATE),
                SkillItem("API Design", SkillLevel.BEGINNER)
            ),
            githubSearchQuery = "good-first-issues:>5 stars:>1000 archived:false"
        )
    )

    fun searchQueryForRole(role: String): String {
        val matched = all.firstOrNull { it.title.equals(role, ignoreCase = true) }
        return matched?.githubSearchQuery ?: "topic:android OR topic:open-source stars:>1000"
    }
}

val CAREER_STATUS_OPTIONS = listOf(
    "College Student",
    "Recent Graduate",
    "Software Developer",
    "AI / ML Learner",
    "Job Seeker"
)

val INTERVIEW_TOPICS = listOf(
    "Android / Kotlin",
    "System Design",
    "Algorithms & DS",
    "Full-Stack Web",
    "AI / ML Engineering",
    "Behavioral & Leadership"
)
