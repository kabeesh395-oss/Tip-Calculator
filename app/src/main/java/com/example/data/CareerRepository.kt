package com.example.data

import android.content.Context
import com.example.R
import com.example.core.OperationType
import com.example.core.handleFirestoreError
import com.example.model.CareerProfile
import com.example.model.InterviewSession
import com.example.model.RepoStudyStatus
import com.example.model.ResumeAuditRecord
import com.example.model.RoadmapStatus
import com.example.model.RoadmapStep
import com.example.model.SavedRepo
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class CareerRepository(private val db: FirebaseFirestore) {

    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private val auth = Firebase.auth

    private fun requireUserId(): String {
        return auth.currentUser?.uid?.takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
    }

    private fun userDocRef(uid: String) = db.collection("users").document(uid)

    private fun <T> Flow<T>.handleObserveError(uid: String, operation: OperationType, path: String): Flow<T> =
        catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val exceptionToLog = firestoreError ?: (error as? Exception)
            if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                handleFirestoreError(exceptionToLog, operation, path)
            }
            throw error
        }

    // --- PROFILE ---

    fun observeProfile(): Flow<CareerProfile?> = flow {
        val uid = requireUserId()
        val path = "users/$uid"
        emitAll(
            userDocRef(uid)
                .snapshots()
                .map { snap ->
                    if (!snap.exists()) null
                    else snap.toObject(CareerProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .handleObserveError(uid, OperationType.GET, path)
        )
    }

    suspend fun ensureInitialProfile(): Result<Unit> {
        val uid = auth.currentUser?.uid?.takeIf { it.isNotBlank() }
            ?: return Result.failure(IllegalStateException("Not authenticated"))
        val path = "users/$uid"
        return try {
            val docRef = userDocRef(uid)
            val snap = docRef.get().await()
            if (!snap.exists()) {
                val displayName = auth.currentUser?.displayName.orEmpty().trim().take(80)
                val payload = mapOf(
                    "userId" to uid,
                    "displayName" to displayName,
                    "currentStatus" to "Software Developer",
                    "targetRole" to "Android / Mobile Engineer",
                    "experienceYears" to 0,
                    "bio" to "",
                    "githubUsername" to "",
                    "skills" to emptyList<String>(),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.set(payload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun updateProfile(
        displayName: String,
        currentStatus: String,
        targetRole: String,
        experienceYears: Int,
        bio: String,
        githubUsername: String,
        skills: List<String>
    ): Result<Unit> {
        var path = "users/unauthenticated"
        return try {
            val uid = requireUserId()
            path = "users/$uid"
            val docRef = userDocRef(uid)
            val cleanDisplay = displayName.trim().take(80)
            val cleanStatus = currentStatus.trim().take(80)
            val cleanRole = targetRole.trim().take(80)
            val cleanYears = experienceYears.coerceIn(0, 60)
            val cleanBio = bio.trim().take(500)
            val cleanGithub = githubUsername.trim().removePrefix("@").take(60)
            val cleanSkills = skills.map { it.trim() }.filter { it.isNotBlank() }.distinct().take(40)

            val snap = docRef.get().await()
            if (!snap.exists()) {
                docRef.set(
                    mapOf(
                        "userId" to uid,
                        "displayName" to cleanDisplay,
                        "currentStatus" to cleanStatus,
                        "targetRole" to cleanRole,
                        "experienceYears" to cleanYears,
                        "bio" to cleanBio,
                        "githubUsername" to cleanGithub,
                        "skills" to cleanSkills,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.update(
                    mapOf(
                        "displayName" to cleanDisplay,
                        "currentStatus" to cleanStatus,
                        "targetRole" to cleanRole,
                        "experienceYears" to cleanYears,
                        "bio" to cleanBio,
                        "githubUsername" to cleanGithub,
                        "skills" to cleanSkills,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateGitHubUsername(username: String): Result<Unit> {
        var path = "users/unauthenticated"
        return try {
            val uid = requireUserId()
            path = "users/$uid"
            val clean = username.trim().removePrefix("@").take(60)
            ensureInitialProfile().getOrThrow()
            userDocRef(uid).update(
                mapOf(
                    "githubUsername" to clean,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    // --- ROADMAP STEPS ---

    fun observeRoadmapSteps(): Flow<List<RoadmapStep>> = flow {
        val uid = requireUserId()
        val path = "users/$uid/roadmapSteps"
        emitAll(
            userDocRef(uid)
                .collection("roadmapSteps")
                .orderBy("priority", Query.Direction.ASCENDING)
                .snapshots()
                .map { snap ->
                    snap.toObjects(RoadmapStep::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .handleObserveError(uid, OperationType.LIST, path)
        )
    }

    suspend fun addRoadmapStep(
        title: String,
        description: String,
        category: String,
        phase: String,
        priority: Int,
        resourceUrl: String? = null
    ): Result<Unit> {
        var path = "users/unauthenticated/roadmapSteps"
        return try {
            val uid = requireUserId()
            val cleanTitle = title.trim().take(140)
            require(cleanTitle.isNotEmpty()) { "Milestone title is required." }
            val cleanCategory = category.trim().ifBlank { "Engineering" }.take(60)
            val cleanPhase = phase.trim().ifBlank { "Core Build" }.take(40)
            val cleanDesc = description.trim().take(1000)
            val cleanUrl = resourceUrl?.trim()?.takeIf { it.isNotBlank() }?.take(400)

            val docRef = userDocRef(uid).collection("roadmapSteps").document()
            path = docRef.path
            val payload = mapOf<String, Any?>(
                "userId" to uid,
                "title" to cleanTitle,
                "description" to cleanDesc,
                "category" to cleanCategory,
                "phase" to cleanPhase,
                "status" to RoadmapStatus.NOT_STARTED.name,
                "priority" to priority.coerceIn(1, 5),
                "resourceUrl" to cleanUrl,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }
            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateRoadmapStepStatus(stepId: String, status: RoadmapStatus): Result<Unit> {
        var path = "users/unauthenticated/roadmapSteps/$stepId"
        return try {
            val uid = requireUserId()
            require(stepId.isNotBlank()) { "Step ID is required." }
            val docRef = userDocRef(uid).collection("roadmapSteps").document(stepId)
            path = docRef.path
            docRef.update(
                mapOf(
                    "status" to status.name,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteRoadmapStep(stepId: String): Result<Unit> {
        var path = "users/unauthenticated/roadmapSteps/$stepId"
        return try {
            val uid = requireUserId()
            require(stepId.isNotBlank()) { "Step ID is required." }
            val docRef = userDocRef(uid).collection("roadmapSteps").document(stepId)
            path = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // --- RESUME AUDITS ---

    fun observeResumeAudits(): Flow<List<ResumeAuditRecord>> = flow {
        val uid = requireUserId()
        val path = "users/$uid/resumeAudits"
        emitAll(
            userDocRef(uid)
                .collection("resumeAudits")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snap ->
                    snap.toObjects(ResumeAuditRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .handleObserveError(uid, OperationType.LIST, path)
        )
    }

    suspend fun saveResumeAudit(record: ResumeAuditRecord): Result<ResumeAuditRecord> {
        var path = "users/unauthenticated/resumeAudits"
        return try {
            val uid = requireUserId()
            val docRef = userDocRef(uid).collection("resumeAudits").document()
            path = docRef.path
            val sanitized = record.copy(
                id = docRef.id,
                userId = uid,
                fileName = record.fileName.trim().ifBlank { "resume.txt" }.take(200),
                targetRole = record.targetRole.trim().ifBlank { "Software Engineer" }.take(80),
                wordCount = record.wordCount.coerceIn(0, 50000),
                atsScore = record.atsScore.coerceIn(0, 100),
                summary = record.summary.trim().ifBlank { "Audit completed." }.take(2000),
                extractedEmail = record.extractedEmail.trim().ifBlank { "Not detected" }.take(150),
                extractedLinks = record.extractedLinks.map { it.trim() }.filter { it.isNotBlank() }.take(15),
                matchedKeywords = record.matchedKeywords.map { it.trim() }.filter { it.isNotBlank() }.take(40),
                missingKeywords = record.missingKeywords.map { it.trim() }.filter { it.isNotBlank() }.take(40),
                strengths = record.strengths.map { it.trim() }.filter { it.isNotBlank() }.take(15),
                improvements = record.improvements.map { it.trim() }.filter { it.isNotBlank() }.take(15)
            )
            val payload = mapOf(
                "userId" to uid,
                "fileName" to sanitized.fileName,
                "targetRole" to sanitized.targetRole,
                "wordCount" to sanitized.wordCount,
                "atsScore" to sanitized.atsScore,
                "summary" to sanitized.summary,
                "extractedEmail" to sanitized.extractedEmail,
                "extractedLinks" to sanitized.extractedLinks,
                "matchedKeywords" to sanitized.matchedKeywords,
                "missingKeywords" to sanitized.missingKeywords,
                "strengths" to sanitized.strengths,
                "improvements" to sanitized.improvements,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(sanitized)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteResumeAudit(auditId: String): Result<Unit> {
        var path = "users/unauthenticated/resumeAudits/$auditId"
        return try {
            val uid = requireUserId()
            val docRef = userDocRef(uid).collection("resumeAudits").document(auditId)
            path = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // --- SAVED OPEN SOURCE REPOS ---

    fun observeSavedRepos(): Flow<List<SavedRepo>> = flow {
        val uid = requireUserId()
        val path = "users/$uid/savedRepos"
        emitAll(
            userDocRef(uid)
                .collection("savedRepos")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snap ->
                    snap.toObjects(SavedRepo::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .handleObserveError(uid, OperationType.LIST, path)
        )
    }

    suspend fun saveGitHubRepo(repo: GitHubRepoDto): Result<Unit> {
        var path = "users/unauthenticated/savedRepos"
        return try {
            val uid = requireUserId()
            require(repo.id > 0L) { "Invalid GitHub repository ID." }
            val docId = "repo_${repo.id}"
            val docRef = userDocRef(uid).collection("savedRepos").document(docId)
            path = docRef.path
            val existingSnap = docRef.get().await()
            if (existingSnap.exists()) {
                docRef.update(
                    mapOf(
                        "stars" to repo.stargazersCount.coerceIn(0, 10_000_000),
                        "forks" to repo.forksCount.coerceIn(0, 10_000_000),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.set(
                    mapOf(
                        "userId" to uid,
                        "githubRepoId" to repo.id,
                        "fullName" to repo.fullName.trim().ifBlank { repo.name }.take(200),
                        "description" to repo.description.orEmpty().trim().take(1000),
                        "language" to repo.language.orEmpty().trim().take(60),
                        "stars" to repo.stargazersCount.coerceIn(0, 10_000_000),
                        "forks" to repo.forksCount.coerceIn(0, 10_000_000),
                        "htmlUrl" to repo.htmlUrl.trim().take(400),
                        "studyStatus" to RepoStudyStatus.SAVED.name,
                        "notes" to "",
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun updateSavedRepo(repoDocId: String, status: RepoStudyStatus, notes: String): Result<Unit> {
        var path = "users/unauthenticated/savedRepos/$repoDocId"
        return try {
            val uid = requireUserId()
            val docRef = userDocRef(uid).collection("savedRepos").document(repoDocId)
            path = docRef.path
            docRef.update(
                mapOf(
                    "studyStatus" to status.name,
                    "notes" to notes.trim().take(1000),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun removeSavedRepo(repoDocId: String): Result<Unit> {
        var path = "users/unauthenticated/savedRepos/$repoDocId"
        return try {
            val uid = requireUserId()
            val docRef = userDocRef(uid).collection("savedRepos").document(repoDocId)
            path = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // --- INTERVIEW SESSIONS ---

    fun observeInterviewSessions(): Flow<List<InterviewSession>> = flow {
        val uid = requireUserId()
        val path = "users/$uid/interviewSessions"
        emitAll(
            userDocRef(uid)
                .collection("interviewSessions")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snap ->
                    snap.toObjects(InterviewSession::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .handleObserveError(uid, OperationType.LIST, path)
        )
    }

    suspend fun saveInterviewSession(session: InterviewSession): Result<Unit> {
        var path = "users/unauthenticated/interviewSessions"
        return try {
            val uid = requireUserId()
            val docRef = userDocRef(uid).collection("interviewSessions").document()
            path = docRef.path
            docRef.set(
                mapOf(
                    "userId" to uid,
                    "topic" to session.topic.trim().ifBlank { "General" }.take(80),
                    "targetRole" to session.targetRole.trim().ifBlank { "Software Engineer" }.take(80),
                    "question" to session.question.trim().ifBlank { "Interview question" }.take(1500),
                    "userAnswer" to session.userAnswer.trim().take(6000),
                    "score" to session.score.coerceIn(0, 100),
                    "feedbackSummary" to session.feedbackSummary.trim().ifBlank { "Evaluation recorded." }.take(2500),
                    "strengths" to session.strengths.map { it.trim() }.filter { it.isNotBlank() }.take(10),
                    "gaps" to session.gaps.map { it.trim() }.filter { it.isNotBlank() }.take(10),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteInterviewSession(sessionId: String): Result<Unit> {
        var path = "users/unauthenticated/interviewSessions/$sessionId"
        return try {
            val uid = requireUserId()
            val docRef = userDocRef(uid).collection("interviewSessions").document(sessionId)
            path = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }
}
