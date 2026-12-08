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
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Route
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.model.RoadmapStatus
import com.example.model.RoadmapStep
import com.example.model.UiState
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.ErrorBannerCard
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPill
import com.example.ui.components.openExternalUrl

@Composable
fun RoadmapScreen(
    targetRole: String,
    roadmapState: UiState<List<RoadmapStep>>,
    isGenerating: Boolean,
    onGenerateAiRoadmap: () -> Unit,
    onAddStep: (title: String, description: String, category: String, phase: String, priority: Int, url: String) -> Unit,
    onCycleStatus: (RoadmapStep) -> Unit,
    onDeleteStep: (String) -> Unit
) {
    val context = LocalContext.current
    var selectedFilter by remember { mutableStateOf<RoadmapStatus?>(null) }
    var showAddDialog by remember { mutableStateOf(false) }

    val allSteps = (roadmapState as? UiState.Success)?.data.orEmpty()
    val filteredSteps = if (selectedFilter == null) {
        allSteps
    } else {
        allSteps.filter { it.statusEnum() == selectedFilter }
    }
    val completedCount = allSteps.count { it.statusEnum() == RoadmapStatus.COMPLETED }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            SectionHeader(
                title = "Career Roadmap",
                subtitle = "Target: ${targetRole.ifBlank { "Software Engineer" }}"
            )
            if (allSteps.isNotEmpty()) {
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "$completedCount of ${allSteps.size} milestones completed",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "${(completedCount * 100 / allSteps.size)}%",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                Spacer(Modifier.height(6.dp))
                LinearProgressIndicator(
                    progress = { completedCount.toFloat() / allSteps.size.toFloat() },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(7.dp)
                )
            }
        }

        // Action Row
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = onGenerateAiRoadmap,
                    enabled = !isGenerating,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("generate_ai_roadmap_button")
                ) {
                    if (isGenerating) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            color = MaterialTheme.colorScheme.onPrimary,
                            strokeWidth = 2.dp
                        )
                        Spacer(Modifier.width(8.dp))
                        Text("Generating...")
                    } else {
                        Icon(Icons.Outlined.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Generate AI Plan")
                    }
                }
                OutlinedButton(
                    onClick = { showAddDialog = true },
                    modifier = Modifier.testTag("add_milestone_button")
                ) {
                    Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Add")
                }
            }
        }

        // Status Filter Chips
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    FilterChip(
                        selected = selectedFilter == null,
                        onClick = { selectedFilter = null },
                        label = { Text("All (${allSteps.size})") }
                    )
                }
                items(RoadmapStatus.entries) { status ->
                    val count = allSteps.count { it.statusEnum() == status }
                    FilterChip(
                        selected = selectedFilter == status,
                        onClick = { selectedFilter = status },
                        label = { Text("${status.label} ($count)") }
                    )
                }
            }
        }

        when (roadmapState) {
            UiState.Loading -> {
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalArrangement = Arrangement.Center
                    ) {
                        CircularProgressIndicator()
                    }
                }
            }

            is UiState.Error -> {
                item { ErrorBannerCard(message = roadmapState.message) }
            }

            is UiState.Success -> {
                if (filteredSteps.isEmpty()) {
                    item {
                        EmptyStateCard(
                            icon = Icons.Outlined.Route,
                            title = if (allSteps.isEmpty()) "Your roadmap is empty" else "No milestones in this filter",
                            description = if (allSteps.isEmpty()) {
                                "Generate a personalized AI roadmap calibrated to your target role and skills, or add custom milestones."
                            } else {
                                "Switch filters above or update milestone statuses."
                            },
                            actionLabel = if (allSteps.isEmpty()) "Generate AI Plan" else null,
                            onAction = if (allSteps.isEmpty()) onGenerateAiRoadmap else null
                        )
                    }
                } else {
                    items(filteredSteps, key = { it.id }) { step ->
                        val status = step.statusEnum()
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(
                                1.dp,
                                if (status == RoadmapStatus.COMPLETED) {
                                    MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)
                                } else {
                                    MaterialTheme.colorScheme.outlineVariant
                                }
                            )
                        ) {
                            Column(modifier = Modifier.padding(16.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        StatusPill(label = step.phase)
                                        StatusPill(label = step.category)
                                        StatusPill(label = "P${step.priority}")
                                    }
                                    IconButton(onClick = { onDeleteStep(step.id) }) {
                                        Icon(
                                            Icons.Outlined.DeleteOutline,
                                            contentDescription = "Delete milestone",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }

                                Text(
                                    text = step.title,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                if (step.description.isNotBlank()) {
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        text = step.description,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }

                                Spacer(Modifier.height(12.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    FilledTonalButton(
                                        onClick = { onCycleStatus(step) },
                                        modifier = Modifier.testTag("milestone_status_${step.id}")
                                    ) {
                                        Text(status.label)
                                    }
                                    if (!step.resourceUrl.isNullOrBlank()) {
                                        TextButton(onClick = { openExternalUrl(context, step.resourceUrl) }) {
                                            Text("Resource")
                                            Spacer(Modifier.width(4.dp))
                                            Icon(
                                                Icons.AutoMirrored.Outlined.OpenInNew,
                                                contentDescription = "Open external resource",
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        AddRoadmapStepDialog(
            onDismiss = { showAddDialog = false },
            onConfirm = { title, desc, cat, phase, priority, url ->
                onAddStep(title, desc, cat, phase, priority, url)
                showAddDialog = false
            }
        )
    }
}

@Composable
private fun AddRoadmapStepDialog(
    onDismiss: () -> Unit,
    onConfirm: (String, String, String, String, Int, String) -> Unit
) {
    var title by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var category by remember { mutableStateOf("Architecture") }
    var phase by remember { mutableStateOf("Core Build") }
    var resourceUrl by remember { mutableStateOf("") }

    val phases = listOf("Foundations", "Core Build", "Portfolio", "Interview Ready")

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add Roadmap Milestone") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Title *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("Deliverable / Details") },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = category,
                    onValueChange = { category = it },
                    label = { Text("Category (e.g. Kotlin, Systems)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(phases) { p ->
                        FilterChip(
                            selected = phase == p,
                            onClick = { phase = p },
                            label = { Text(p) }
                        )
                    }
                }
                OutlinedTextField(
                    value = resourceUrl,
                    onValueChange = { resourceUrl = it },
                    label = { Text("GitHub / Docs URL (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(title, description, category, phase, 2, resourceUrl) },
                enabled = title.trim().isNotEmpty()
            ) {
                Text("Add")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
