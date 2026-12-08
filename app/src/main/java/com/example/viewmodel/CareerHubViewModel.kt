package com.example.viewmodel

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.CareerAiService
import com.example.ai.GeneratedInterviewQuestion
import com.example.ai.GitHubPortfolioReviewResult
import com.example.ai.InterviewEvaluationAiResult
import com.example.data.CareerRepository
import com.example.data.GitHubRepoDto
import com.example.data.GitHubRepository
import com.example.data.GitHubUserBundle
import com.example.data.PdfResumeParser
import com.example.data.ResumeParseOutcome
import com.example.model.CareerProfile
import com.example.model.CareerTargetPreset
import com.example.model.CareerTargetPresets
import com.example.model.InterviewSession
import com.example.model.RepoStudyStatus
import com.example.model.ResumeAuditRecord
import com.example.model.ResumePipelineState
import com.example.model.RoadmapStatus
import com.example.model.RoadmapStep
import com.example.model.SavedRepo
import com.example.model.SkillItem
import com.example.model.UiState
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

private const val TAG = "CareerHubViewModel"

data class OpenSourceUiState(
    val searchQuery: String = "",
    val selectedCategoryLabel: String = "Android / Compose",
    val searchSort: String = "stars",
    val discoverState: UiState<List<GitHubRepoDto>> = UiState.Loading,
    val portfolioState: UiState<GitHubUserBundle?> = UiState.Success(null),
    val portfolioReviewLoading: Boolean = false,
    val portfolioReview: GitHubPortfolioReviewResult? = null,
    val portfolioReviewError: String? = null
)

data class InterviewUiState(
    val selectedTopic: String = "Android / Kotlin",
    val currentQuestion: GeneratedInterviewQuestion? = null,
    val showHint: Boolean = false,
    val userAnswer: String = "",
    val isGeneratingQuestion: Boolean = false,
    val isEvaluating: Boolean = false,
    val lastEvaluation: InterviewEvaluationAiResult? = null,
    val errorMessage: String? = null
)

class CareerHubViewModel(
    private val repository: CareerRepository,
    private val gitHubRepository: GitHubRepository = GitHubRepository(),
    private val aiService: CareerAiService = CareerAiService()
) : ViewModel() {

    private fun <T> Flow<T>.toSafeUiState(fallbackMessage: String): StateFlow<UiState<T>> =
        map<T, UiState<T>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val root = firestoreError ?: error
                emit(UiState.Error(root.message ?: fallbackMessage))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000L),
                initialValue = UiState.Loading
            )

    val profileState: StateFlow<UiState<CareerProfile?>> =
        repository.observeProfile().toSafeUiState("Failed to load career profile.")

    val roadmapState: StateFlow<UiState<List<RoadmapStep>>> =
        repository.observeRoadmapSteps().toSafeUiState("Failed to load career roadmap.")

    val resumeAuditsState: StateFlow<UiState<List<ResumeAuditRecord>>> =
        repository.observeResumeAudits().toSafeUiState("Failed to load resume audits.")

    val savedReposState: StateFlow<UiState<List<SavedRepo>>> =
        repository.observeSavedRepos().toSafeUiState("Failed to load saved repositories.")

    val interviewSessionsState: StateFlow<UiState<List<InterviewSession>>> =
        repository.observeInterviewSessions().toSafeUiState("Failed to load interview history.")

    private val _resumePipeline = MutableStateFlow<ResumePipelineState>(ResumePipelineState.NoResume)
    val resumePipeline: StateFlow<ResumePipelineState> = _resumePipeline.asStateFlow()

    private val _resumeError = MutableStateFlow<String?>(null)
    val resumeError: StateFlow<String?> = _resumeError.asStateFlow()

    private val _roadmapGenerating = MutableStateFlow(false)
    val roadmapGenerating: StateFlow<Boolean> = _roadmapGenerating.asStateFlow()

    private val _openSourceState = MutableStateFlow(OpenSourceUiState())
    val openSourceState: StateFlow<OpenSourceUiState> = _openSourceState.asStateFlow()

    private val _interviewState = MutableStateFlow(InterviewUiState())
    val interviewState: StateFlow<InterviewUiState> = _interviewState.asStateFlow()

    private val _snackbarMessage = MutableStateFlow<String?>(null)
    val snackbarMessage: StateFlow<String?> = _snackbarMessage.asStateFlow()

    init {
        viewModelScope.launch {
            repository.ensureInitialProfile()
        }
        searchOpenSourceRepos(
            query = "topic:jetpack-compose topic:android language:kotlin stars:>500",
            categoryLabel = "Android / Compose"
        )
    }

    fun clearSnackbar() {
        _snackbarMessage.value = null
    }

    private fun currentProfileOrDefault(): CareerProfile {
        return (profileState.value as? UiState.Success)?.data ?: CareerProfile()
    }

    // --- PROFILE & CALIBRATION ---

    fun saveCareerProfile(
        displayName: String,
        currentStatus: String,
        targetRole: String,
        experienceYears: Int,
        bio: String,
        githubUsername: String,
        skills: List<SkillItem>
    ) {
        viewModelScope.launch {
            val result = repository.updateProfile(
                displayName = displayName,
                currentStatus = currentStatus,
                targetRole = targetRole,
                experienceYears = experienceYears,
                bio = bio,
                githubUsername = githubUsername,
                skills = skills.map { it.encode() }
            )
            result.onSuccess {
                _snackbarMessage.value = "Career profile saved and synced."
                val cleanHandle = githubUsername.trim().removePrefix("@")
                if (cleanHandle.isNotBlank()) {
                    loadGitHubPortfolio(cleanHandle)
                }
            }.onFailure { err ->
                _snackbarMessage.value = err.localizedMessage ?: "Failed to save profile."
            }
        }
    }

    fun applyCareerPreset(preset: CareerTargetPreset) {
        val current = currentProfileOrDefault()
        val existingMap = current.parsedSkills().associateBy { it.name.lowercase() }.toMutableMap()
        // Merge recommended skills without silently overwriting existing calibrated skills
        for (skill in preset.recommendedSkills) {
            existingMap.putIfAbsent(skill.name.lowercase(), skill)
        }
        val mergedSkills = existingMap.values.toList().take(40)

        viewModelScope.launch {
            val result = repository.updateProfile(
                displayName = current.displayName,
                currentStatus = current.currentStatus,
                targetRole = preset.title,
                experienceYears = current.experienceYears,
                bio = current.bio,
                githubUsername = current.githubUsername,
                skills = mergedSkills.map { it.encode() }
            )
            result.onSuccess {
                _snackbarMessage.value = "Applied '${preset.title}' preset (existing data preserved)."
            }.onFailure { err ->
                _snackbarMessage.value = err.localizedMessage ?: "Failed to apply preset."
            }
        }
    }

    // --- RESUME PIPELINE (STRICT STATE MACHINE) ---

    fun clearCurrentResume() {
        _resumeError.value = null
        _resumePipeline.value = ResumePipelineState.NoResume
    }

    fun uploadAndParseResumeUri(context: Context, uri: Uri) {
        val fileName = PdfResumeParser.resolveDisplayName(context, uri)
        // Clear any stale resume data immediately before processing the replacement
        _resumeError.value = null
        _resumePipeline.value = ResumePipelineState.Uploading(fileName)

        viewModelScope.launch {
            _resumePipeline.value = ResumePipelineState.Parsing(fileName)
            when (val outcome = PdfResumeParser.parseUri(context, uri, fileName)) {
                is ResumeParseOutcome.Failure -> {
                    _resumePipeline.value = ResumePipelineState.ParseFailed(fileName, outcome.reason)
                }
                is ResumeParseOutcome.Success -> {
                    _resumePipeline.value = ResumePipelineState.Parsed(outcome.data)
                    _resumePipeline.value = ResumePipelineState.AtsReady(outcome.data, auditing = false)
                }
            }
        }
    }

    fun parsePastedResumeText(rawText: String) {
        val fileName = "Pasted Resume.txt"
        _resumeError.value = null
        _resumePipeline.value = ResumePipelineState.Parsing(fileName)

        when (val outcome = PdfResumeParser.parseRawText(fileName, rawText)) {
            is ResumeParseOutcome.Failure -> {
                _resumePipeline.value = ResumePipelineState.ParseFailed(fileName, outcome.reason)
            }
            is ResumeParseOutcome.Success -> {
                _resumePipeline.value = ResumePipelineState.Parsed(outcome.data)
                _resumePipeline.value = ResumePipelineState.AtsReady(outcome.data, auditing = false)
            }
        }
    }

    fun runAtsAuditOnParsedResume() {
        val extracted = when (val current = _resumePipeline.value) {
            is ResumePipelineState.Parsed -> current.extracted
            is ResumePipelineState.AtsReady -> current.extracted
            is ResumePipelineState.Audited -> current.extracted
            else -> return
        }
        val profile = currentProfileOrDefault()
        val targetRole = profile.targetRole.ifBlank { "Software Engineer" }
        val calibratedSkills = profile.parsedSkills().map { it.name }

        _resumeError.value = null
        _resumePipeline.value = ResumePipelineState.AtsReady(extracted, auditing = true)

        viewModelScope.launch {
            try {
                val aiAudit = aiService.auditResumeAts(
                    extracted = extracted,
                    targetRole = targetRole,
                    calibratedSkills = calibratedSkills
                )
                val record = ResumeAuditRecord(
                    fileName = extracted.fileName,
                    targetRole = targetRole,
                    wordCount = extracted.wordCount,
                    atsScore = aiAudit.atsScore,
                    summary = aiAudit.summary,
                    extractedEmail = extracted.detectedEmail,
                    extractedLinks = extracted.detectedLinks,
                    matchedKeywords = aiAudit.matchedKeywords,
                    missingKeywords = aiAudit.missingKeywords,
                    strengths = aiAudit.strengths,
                    improvements = aiAudit.improvements
                )
                val saveResult = repository.saveResumeAudit(record)
                val finalRecord = saveResult.getOrElse { record }
                _resumePipeline.value = ResumePipelineState.Audited(extracted, finalRecord)
                if (saveResult.isFailure) {
                    _snackbarMessage.value = "Audit finished, but cloud save failed: ${saveResult.exceptionOrNull()?.localizedMessage}"
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "ATS audit timed out", e)
                _resumePipeline.value = ResumePipelineState.AtsReady(extracted, auditing = false)
                _resumeError.value = "ATS analysis timed out. Please retry."
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "ATS audit failed", e)
                _resumePipeline.value = ResumePipelineState.AtsReady(extracted, auditing = false)
                _resumeError.value = e.localizedMessage ?: "ATS analysis failed."
            }
        }
    }

    fun deleteAuditRecord(auditId: String) {
        viewModelScope.launch {
            repository.deleteResumeAudit(auditId).onFailure { err ->
                _snackbarMessage.value = err.localizedMessage ?: "Could not delete audit record."
            }
        }
    }

    // --- ROADMAP ---

    fun addCustomRoadmapStep(
        title: String,
        description: String,
        category: String,
        phase: String,
        priority: Int,
        resourceUrl: String
    ) {
        viewModelScope.launch {
            repository.addRoadmapStep(
                title = title,
                description = description,
                category = category,
                phase = phase,
                priority = priority,
                resourceUrl = resourceUrl.takeIf { it.isNotBlank() }
            ).onSuccess {
                _snackbarMessage.value = "Milestone added to roadmap."
            }.onFailure { err ->
                _snackbarMessage.value = err.localizedMessage ?: "Failed to add milestone."
            }
        }
    }

    fun cycleRoadmapStatus(step: RoadmapStep) {
        val next = step.statusEnum().next()
        viewModelScope.launch {
            repository.updateRoadmapStepStatus(step.id, next).onFailure { err ->
                _snackbarMessage.value = err.localizedMessage ?: "Failed to update milestone status."
            }
        }
    }

    fun deleteRoadmapStep(stepId: String) {
        viewModelScope.launch {
            repository.deleteRoadmapStep(stepId).onFailure { err ->
                _snackbarMessage.value = err.localizedMessage ?: "Failed to delete milestone."
            }
        }
    }

    fun generateAiRoadmap() {
        if (_roadmapGenerating.value) return
        val profile = currentProfileOrDefault()
        val existingTitles = (roadmapState.value as? UiState.Success)?.data?.map { it.title }.orEmpty()

        viewModelScope.launch {
            _roadmapGenerating.value = true
            try {
                val items = aiService.generateRoadmap(profile, existingTitles)
                if (items.isEmpty()) {
                    _snackbarMessage.value = "AI could not generate new roadmap milestones. Please try again."
                } else {
                    var addedCount = 0
                    for (item in items) {
                        val res = repository.addRoadmapStep(
                            title = item.title,
                            description = item.description,
                            category = item.category,
                            phase = item.phase,
                            priority = item.priority,
                            resourceUrl = item.resourceUrl.takeIf { it.startsWith("http", ignoreCase = true) }
                        )
                        if (res.isSuccess) addedCount++
                    }
                    _snackbarMessage.value = "Added $addedCount tailored milestones for ${profile.targetRole}."
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Roadmap generation timed out", e)
                _snackbarMessage.value = "Roadmap generation timed out. Please try again."
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Roadmap generation failed", e)
                _snackbarMessage.value = e.localizedMessage ?: "Failed to generate AI roadmap."
            } finally {
                _roadmapGenerating.value = false
            }
        }
    }

    // --- OPEN SOURCE & GITHUB ---

    fun searchOpenSourceRepos(
        query: String,
        categoryLabel: String = _openSourceState.value.selectedCategoryLabel,
        sort: String = _openSourceState.value.searchSort
    ) {
        _openSourceState.update {
            it.copy(
                searchQuery = query,
                selectedCategoryLabel = categoryLabel,
                searchSort = sort,
                discoverState = UiState.Loading
            )
        }
        viewModelScope.launch {
            val result = gitHubRepository.searchOpenSourceRepos(query = query, sort = sort)
            _openSourceState.update { state ->
                result.fold(
                    onSuccess = { repos -> state.copy(discoverState = UiState.Success(repos)) },
                    onFailure = { err -> state.copy(discoverState = UiState.Error(err.localizedMessage ?: "GitHub search failed.")) }
                )
            }
        }
    }

    fun searchOpenSourceForCurrentRole() {
        val role = currentProfileOrDefault().targetRole
        searchOpenSourceRepos(
            query = CareerTargetPresets.searchQueryForRole(role),
            categoryLabel = role
        )
    }

    fun connectAndLoadGitHub(username: String) {
        val clean = username.trim().removePrefix("@")
        if (clean.isBlank()) {
            _snackbarMessage.value = "Enter a GitHub username to connect."
            return
        }
        viewModelScope.launch {
            loadGitHubPortfolio(clean)
            repository.updateGitHubUsername(clean)
        }
    }

    fun loadGitHubPortfolio(username: String) {
        val clean = username.trim().removePrefix("@")
        if (clean.isBlank()) {
            _openSourceState.update { it.copy(portfolioState = UiState.Success(null), portfolioReview = null) }
            return
        }
        _openSourceState.update {
            it.copy(
                portfolioState = UiState.Loading,
                portfolioReview = null,
                portfolioReviewError = null
            )
        }
        viewModelScope.launch {
            val result = gitHubRepository.fetchUserPortfolio(clean)
            _openSourceState.update { state ->
                result.fold(
                    onSuccess = { bundle -> state.copy(portfolioState = UiState.Success(bundle)) },
                    onFailure = { err -> state.copy(portfolioState = UiState.Error(err.localizedMessage ?: "Failed to load GitHub profile.")) }
                )
            }
        }
    }

    fun runAiGitHubPortfolioReview() {
        val bundle = (_openSourceState.value.portfolioState as? UiState.Success)?.data ?: return
        val targetRole = currentProfileOrDefault().targetRole.ifBlank { "Software Engineer" }
        _openSourceState.update { it.copy(portfolioReviewLoading = true, portfolioReviewError = null) }

        viewModelScope.launch {
            try {
                val review = aiService.reviewGitHubPortfolio(
                    username = bundle.profile.login,
                    targetRole = targetRole,
                    repos = bundle.repos
                )
                _openSourceState.update {
                    it.copy(portfolioReviewLoading = false, portfolioReview = review)
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "GitHub review timed out", e)
                _openSourceState.update {
                    it.copy(portfolioReviewLoading = false, portfolioReviewError = "Portfolio analysis timed out. Please retry.")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "GitHub review failed", e)
                _openSourceState.update {
                    it.copy(portfolioReviewLoading = false, portfolioReviewError = e.localizedMessage ?: "Portfolio review failed.")
                }
            }
        }
    }

    fun saveRepoToLearningList(repo: GitHubRepoDto) {
        viewModelScope.launch {
            repository.saveGitHubRepo(repo)
                .onSuccess { _snackbarMessage.value = "Saved ${repo.fullName} to your Open Source list." }
                .onFailure { err -> _snackbarMessage.value = err.localizedMessage ?: "Failed to save repository." }
        }
    }

    fun updateSavedRepoProgress(savedRepo: SavedRepo, newStatus: RepoStudyStatus, notes: String) {
        viewModelScope.launch {
            repository.updateSavedRepo(savedRepo.id, newStatus, notes)
                .onSuccess { _snackbarMessage.value = "Updated ${savedRepo.fullName}." }
                .onFailure { err -> _snackbarMessage.value = err.localizedMessage ?: "Failed to update repository." }
        }
    }

    fun removeSavedRepo(repoDocId: String) {
        viewModelScope.launch {
            repository.removeSavedRepo(repoDocId)
                .onFailure { err -> _snackbarMessage.value = err.localizedMessage ?: "Failed to remove repository." }
        }
    }

    // --- INTERVIEW PREP ---

    fun selectInterviewTopic(topic: String) {
        _interviewState.update { it.copy(selectedTopic = topic, errorMessage = null) }
    }

    fun updateInterviewAnswer(answer: String) {
        _interviewState.update { it.copy(userAnswer = answer) }
    }

    fun toggleInterviewHint() {
        _interviewState.update { it.copy(showHint = !it.showHint) }
    }

    fun generateInterviewQuestion() {
        val state = _interviewState.value
        if (state.isGeneratingQuestion) return
        val profile = currentProfileOrDefault()
        val recentQuestions = (interviewSessionsState.value as? UiState.Success)?.data
            ?.map { it.question }.orEmpty()

        _interviewState.update {
            it.copy(
                isGeneratingQuestion = true,
                errorMessage = null,
                lastEvaluation = null,
                userAnswer = "",
                showHint = false
            )
        }
        viewModelScope.launch {
            try {
                val question = aiService.generateInterviewQuestion(
                    topic = state.selectedTopic,
                    targetRole = profile.targetRole.ifBlank { "Software Engineer" },
                    experienceYears = profile.experienceYears,
                    previousQuestions = recentQuestions
                )
                _interviewState.update {
                    it.copy(isGeneratingQuestion = false, currentQuestion = question)
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Interview question timed out", e)
                _interviewState.update {
                    it.copy(isGeneratingQuestion = false, errorMessage = "Question generation timed out. Please retry.")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Interview question failed", e)
                _interviewState.update {
                    it.copy(isGeneratingQuestion = false, errorMessage = e.localizedMessage ?: "Failed to generate question.")
                }
            }
        }
    }

    fun submitInterviewAnswer() {
        val state = _interviewState.value
        val question = state.currentQuestion ?: return
        val answer = state.userAnswer.trim()
        if (answer.length < 15) {
            _interviewState.update { it.copy(errorMessage = "Please write a more detailed response (at least 15 characters) before evaluating.") }
            return
        }
        val profile = currentProfileOrDefault()
        val targetRole = profile.targetRole.ifBlank { "Software Engineer" }

        _interviewState.update { it.copy(isEvaluating = true, errorMessage = null) }
        viewModelScope.launch {
            try {
                val eval = aiService.evaluateInterviewAnswer(
                    topic = state.selectedTopic,
                    targetRole = targetRole,
                    question = question.question,
                    userAnswer = answer
                )
                _interviewState.update { it.copy(isEvaluating = false, lastEvaluation = eval) }

                repository.saveInterviewSession(
                    InterviewSession(
                        topic = state.selectedTopic,
                        targetRole = targetRole,
                        question = question.question,
                        userAnswer = answer,
                        score = eval.score,
                        feedbackSummary = eval.feedbackSummary,
                        strengths = eval.strengths,
                        gaps = eval.gaps
                    )
                ).onFailure { err ->
                    _snackbarMessage.value = "Evaluated, but failed to save session: ${err.localizedMessage}"
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Interview evaluation timed out", e)
                _interviewState.update {
                    it.copy(isEvaluating = false, errorMessage = "Answer evaluation timed out. Please retry.")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Interview evaluation failed", e)
                _interviewState.update {
                    it.copy(isEvaluating = false, errorMessage = e.localizedMessage ?: "Evaluation failed.")
                }
            }
        }
    }

    fun deleteInterviewSession(sessionId: String) {
        viewModelScope.launch {
            repository.deleteInterviewSession(sessionId).onFailure { err ->
                _snackbarMessage.value = err.localizedMessage ?: "Failed to delete interview session."
            }
        }
    }
}
