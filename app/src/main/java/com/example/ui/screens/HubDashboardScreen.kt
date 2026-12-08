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
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Route
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.CareerProfile
import com.example.model.InterviewSession
import com.example.model.ResumeAuditRecord
import com.example.model.RoadmapStatus
import com.example.model.RoadmapStep
import com.example.model.SavedRepo
import com.example.model.UiState
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.ErrorBannerCard
import com.example.ui.components.MetricCard
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPill
import com.example.ui.components.TagFlowGroup

@Composable
fun HubDashboardScreen(
    profileState: UiState<CareerProfile?>,
    roadmapState: UiState<List<RoadmapStep>>,
    resumeAuditsState: UiState<List<ResumeAuditRecord>>,
    savedReposState: UiState<List<SavedRepo>>,
    interviewSessionsState: UiState<List<InterviewSession>>,
    onOpenProfile: () -> Unit,
    onNavigateToResume: () -> Unit,
    onNavigateToRoadmap: () -> Unit,
    onNavigateToOpenSource: () -> Unit,
    onNavigateToInterview: () -> Unit,
    onCycleStepStatus: (RoadmapStep) -> Unit
) {
    val profile = (profileState as? UiState.Success)?.data
    val steps = (roadmapState as? UiState.Success)?.data.orEmpty()
    val audits = (resumeAuditsState as? UiState.Success)?.data.orEmpty()
    val savedRepos = (savedReposState as? UiState.Success)?.data.orEmpty()
    val sessions = (interviewSessionsState as? UiState.Success)?.data.orEmpty()

    val completedSteps = steps.count { it.statusEnum() == RoadmapStatus.COMPLETED }
    val latestAudit = audits.firstOrNull()
    val averageInterviewScore = if (sessions.isNotEmpty()) {
        sessions.map { it.score }.average().toInt()
    } else null

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        if (profileState is UiState.Error) {
            item { ErrorBannerCard(message = profileState.message) }
        }

        // Career Target Header Card
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        StatusPill(
                            label = profile?.currentStatus?.ifBlank { "Career Workspace" } ?: "Career Workspace",
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        StatusPill(
                            label = "Cloud Synced",
                            containerColor = MaterialTheme.colorScheme.secondaryContainer,
                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    }

                    Spacer(Modifier.height(12.dp))

                    Text(
                        text = profile?.targetRole?.ifBlank { "Set Your Career Target" } ?: "Set Your Career Target",
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )

                    Spacer(Modifier.height(4.dp))
                    val greetingName = profile?.displayName?.takeIf { it.isNotBlank() }
                    Text(
                        text = buildString {
                            if (greetingName != null) append("$greetingName • ")
                            val skillCount = profile?.parsedSkills()?.size ?: 0
                            append(if (skillCount == 0) "No skills calibrated yet" else "$skillCount calibrated skills")
                            if (profile != null && profile.githubUsername.isNotBlank()) {
                                append(" • @${profile.githubUsername}")
                            } else {
                                append(" • GitHub not connected")
                            }
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    val topSkills = profile?.parsedSkills()?.take(6)?.map { "${it.name} · ${it.level.label}" }.orEmpty()
                    if (topSkills.isNotEmpty()) {
                        Spacer(Modifier.height(12.dp))
                        TagFlowGroup(items = topSkills)
                    }

                    Spacer(Modifier.height(16.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = onOpenProfile,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("hub_calibrate_profile_button")
                        ) {
                            Icon(Icons.Outlined.Tune, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Calibrate")
                        }
                        FilledTonalButton(
                            onClick = onNavigateToOpenSource,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("hub_explore_oss_button")
                        ) {
                            Icon(Icons.Outlined.Code, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Open Source")
                        }
                    }
                }
            }
        }

        // Honest Real Metrics Grid (2x2)
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    MetricCard(
                        label = "Latest ATS",
                        value = latestAudit?.let { "${it.atsScore}/100" } ?: "—",
                        detail = latestAudit?.fileName ?: "No resume audited yet",
                        icon = Icons.Outlined.Description,
                        modifier = Modifier.weight(1f)
                    )
                    MetricCard(
                        label = "Roadmap",
                        value = if (steps.isEmpty()) "0/0" else "$completedSteps/${steps.size}",
                        detail = if (steps.isEmpty()) "No milestones yet" else "${(completedSteps * 100 / steps.size)}% completed",
                        icon = Icons.Outlined.Route,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    MetricCard(
                        label = "Saved Repos",
                        value = "${savedRepos.size}",
                        detail = if (savedRepos.isEmpty()) "Explore GitHub repos" else "Open-source watchlist",
                        icon = Icons.Outlined.Code,
                        modifier = Modifier.weight(1f)
                    )
                    MetricCard(
                        label = "Interviews",
                        value = averageInterviewScore?.let { "$it/100" } ?: "—",
                        detail = if (sessions.isEmpty()) "No sessions yet" else "${sessions.size} evaluated",
                        icon = Icons.Outlined.Forum,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // Quick Launch Actions
        item {
            SectionHeader(
                title = "Core Workflows",
                subtitle = "Jump directly into active career preparation modules"
            )
        }
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onNavigateToResume,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("hub_audit_resume_button")
                ) {
                    Text("Audit Resume", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                OutlinedButton(
                    onClick = onNavigateToInterview,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("hub_practice_interview_button")
                ) {
                    Text("Mock Interview", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }

        // Next Priority Roadmap Milestones
        item {
            SectionHeader(
                title = "Active Roadmap Focus",
                subtitle = if (steps.isEmpty()) "Generate or add milestones to track progress" else "$completedSteps of ${steps.size} milestones completed",
                action = {
                    FilledTonalButton(onClick = onNavigateToRoadmap) {
                        Text("View All")
                        Spacer(Modifier.width(4.dp))
                        Icon(
                            Icons.AutoMirrored.Outlined.ArrowForward,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            )
            if (steps.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                LinearProgressIndicator(
                    progress = { completedSteps.toFloat() / steps.size.toFloat() },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                )
            }
        }

        val activeSteps = steps.filter { it.statusEnum() != RoadmapStatus.COMPLETED }.take(3)
        if (activeSteps.isEmpty()) {
            item {
                EmptyStateCard(
                    icon = if (steps.isEmpty()) Icons.Outlined.Route else Icons.Outlined.CheckCircle,
                    title = if (steps.isEmpty()) "No roadmap milestones yet" else "All current milestones completed",
                    description = if (steps.isEmpty()) {
                        "Calibrate your skills and generate a tailored roadmap for your target role."
                    } else {
                        "Generate new advanced milestones or explore open-source projects to build portfolio depth."
                    },
                    actionLabel = "Open Roadmap",
                    onAction = onNavigateToRoadmap
                )
            }
        } else {
            items(activeSteps, key = { it.id }) { step ->
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                StatusPill(label = step.phase)
                                StatusPill(label = step.category)
                            }
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = step.title,
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            if (step.description.isNotBlank()) {
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = step.description,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        Spacer(Modifier.width(8.dp))
                        FilledTonalButton(onClick = { onCycleStepStatus(step) }) {
                            Text(step.statusEnum().label)
                        }
                    }
                }
            }
        }

        // GitHub Profile Quick Status
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Person,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(24.dp)
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (profile?.githubUsername.isNullOrBlank()) "GitHub Profile: Not connected" else "GitHub: @${profile?.githubUsername}",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = if (profile?.githubUsername.isNullOrBlank()) {
                                "Link your GitHub username to inspect real repositories and run an AI portfolio audit."
                            } else {
                                "Open the Open Source tab to browse your repos and analyze portfolio readiness."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    OutlinedButton(onClick = onNavigateToOpenSource) {
                        Text(if (profile?.githubUsername.isNullOrBlank()) "Connect" else "Open")
                    }
                }
            }
        }
    }
}
