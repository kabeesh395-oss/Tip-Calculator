package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material.icons.outlined.Send
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.model.INTERVIEW_TOPICS
import com.example.model.InterviewSession
import com.example.model.UiState
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.ErrorBannerCard
import com.example.ui.components.ScoreRing
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPill
import com.example.viewmodel.InterviewUiState

@Composable
fun InterviewScreen(
    targetRole: String,
    interviewState: InterviewUiState,
    sessionsState: UiState<List<InterviewSession>>,
    onSelectTopic: (String) -> Unit,
    onGenerateQuestion: () -> Unit,
    onToggleHint: () -> Unit,
    onAnswerChange: (String) -> Unit,
    onSubmitAnswer: () -> Unit,
    onDeleteSession: (String) -> Unit
) {
    val sessions = (sessionsState as? UiState.Success)?.data.orEmpty()

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            SectionHeader(
                title = "Interview Preparation",
                subtitle = "Role-calibrated practice for ${targetRole.ifBlank { "Software Engineer" }}"
            )
        }

        // Topic Chips
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(INTERVIEW_TOPICS) { topic ->
                    FilterChip(
                        selected = interviewState.selectedTopic == topic,
                        onClick = { onSelectTopic(topic) },
                        label = { Text(topic) }
                    )
                }
            }
        }

        item {
            Button(
                onClick = onGenerateQuestion,
                enabled = !interviewState.isGeneratingQuestion && !interviewState.isEvaluating,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("generate_interview_question_button")
            ) {
                if (interviewState.isGeneratingQuestion) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        color = MaterialTheme.colorScheme.onPrimary,
                        strokeWidth = 2.dp
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("Generating Question...")
                } else {
                    Icon(Icons.Outlined.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(if (interviewState.currentQuestion == null) "Generate Interview Prompt" else "Next Question")
                }
            }
        }

        if (interviewState.errorMessage != null) {
            item { ErrorBannerCard(message = interviewState.errorMessage) }
        }

        // Active Question & Answer Workspace
        val question = interviewState.currentQuestion
        if (question == null) {
            item {
                EmptyStateCard(
                    icon = Icons.Outlined.Forum,
                    title = "Ready for a mock interview?",
                    description = "Select a topic above and generate a realistic question tailored to your target role and experience level. You will receive rubric-based scoring and concrete feedback."
                )
            }
        } else {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            StatusPill(
                                label = interviewState.selectedTopic,
                                containerColor = MaterialTheme.colorScheme.primaryContainer,
                                contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            StatusPill(label = question.difficulty)
                        }

                        Text(
                            text = question.question,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )

                        if (question.evaluationCriteria.isNotEmpty()) {
                            Text(
                                text = "Rubric Focus: ${question.evaluationCriteria.joinToString(" · ")}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        if (question.hint.isNotBlank()) {
                            OutlinedButton(onClick = onToggleHint) {
                                Icon(Icons.Outlined.Lightbulb, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(if (interviewState.showHint) "Hide Hint" else "Show Hint")
                            }
                            if (interviewState.showHint) {
                                Text(
                                    text = question.hint,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }

                        OutlinedTextField(
                            value = interviewState.userAnswer,
                            onValueChange = onAnswerChange,
                            label = { Text("Your Answer") },
                            placeholder = { Text("Explain your architecture, trade-offs, complexity, or STAR story...") },
                            minLines = 5,
                            maxLines = 10,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("interview_answer_input")
                        )

                        FilledTonalButton(
                            onClick = onSubmitAnswer,
                            enabled = !interviewState.isEvaluating && interviewState.userAnswer.trim().length >= 15,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("evaluate_answer_button")
                        ) {
                            if (interviewState.isEvaluating) {
                                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                                Spacer(Modifier.width(8.dp))
                                Text("Evaluating Response...")
                            } else {
                                Icon(Icons.Outlined.Send, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Evaluate Answer")
                            }
                        }
                    }
                }
            }
        }

        // Evaluation Result
        val evaluation = interviewState.lastEvaluation
        if (evaluation != null) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f))
                ) {
                    Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            ScoreRing(score = evaluation.score, label = "SCORE", size = 76.dp)
                            Spacer(Modifier.width(14.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Evaluation Feedback", style = MaterialTheme.typography.titleMedium)
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = evaluation.feedbackSummary,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        if (evaluation.strengths.isNotEmpty()) {
                            Text("Strengths", style = MaterialTheme.typography.titleSmall)
                            evaluation.strengths.forEach { s ->
                                Text("• $s", style = MaterialTheme.typography.bodySmall)
                            }
                        }

                        if (evaluation.gaps.isNotEmpty()) {
                            Text("Gaps & Missed Concepts", style = MaterialTheme.typography.titleSmall)
                            evaluation.gaps.forEach { g ->
                                Text("• $g", style = MaterialTheme.typography.bodySmall)
                            }
                        }

                        if (evaluation.improvedOutline.isNotBlank()) {
                            Text("High-Scoring Answer Outline", style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = evaluation.improvedOutline,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }

        // Session History
        if (sessions.isNotEmpty()) {
            item {
                SectionHeader(
                    title = "Practice History",
                    subtitle = "${sessions.size} saved sessions"
                )
            }
            items(sessions, key = { it.id }) { session ->
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            ScoreRing(score = session.score, label = "PTS", size = 54.dp)
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(session.topic, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                                Text(session.question, style = MaterialTheme.typography.titleSmall, maxLines = 2)
                            }
                            IconButton(onClick = { onDeleteSession(session.id) }) {
                                Icon(Icons.Outlined.DeleteOutline, contentDescription = "Delete session")
                            }
                        }
                        Text(
                            text = session.feedbackSummary,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}
