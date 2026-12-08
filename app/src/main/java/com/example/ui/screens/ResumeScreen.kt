package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.UploadFile
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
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
import com.example.model.ExtractedResumeData
import com.example.model.ResumeAuditRecord
import com.example.model.ResumePipelineState
import com.example.model.UiState
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.ErrorBannerCard
import com.example.ui.components.ScoreRing
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPill
import com.example.ui.components.TagFlowGroup

@Composable
fun ResumeScreen(
    targetRole: String,
    pipelineState: ResumePipelineState,
    resumeError: String?,
    auditsState: UiState<List<ResumeAuditRecord>>,
    onPickFile: (Uri) -> Unit,
    onParsePastedText: (String) -> Unit,
    onRunAtsAudit: () -> Unit,
    onClearResume: () -> Unit,
    onDeleteAudit: (String) -> Unit
) {
    val context = LocalContext.current
    var showPasteEditor by remember { mutableStateOf(false) }
    var pastedText by remember { mutableStateOf("") }

    val documentPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            showPasteEditor = false
            onPickFile(uri)
        }
    }

    val savedAudits = (auditsState as? UiState.Success)?.data.orEmpty()

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Pipeline Stage Indicator Header
        item {
            val stageLabel = when (pipelineState) {
                ResumePipelineState.NoResume -> "STAGE: NO RESUME"
                is ResumePipelineState.Uploading -> "STAGE: UPLOADING"
                is ResumePipelineState.Parsing -> "STAGE: PARSING"
                is ResumePipelineState.ParseFailed -> "STAGE: PARSE FAILED"
                is ResumePipelineState.Parsed -> "STAGE: PARSED"
                is ResumePipelineState.AtsReady -> if (pipelineState.auditing) "STAGE: AUDITING ATS" else "STAGE: ATS READY"
                is ResumePipelineState.Audited -> "STAGE: AUDITED"
            }
            SectionHeader(
                title = "Resume & ATS Audit",
                subtitle = "Target Role: ${targetRole.ifBlank { "Software Engineer" }}",
                action = {
                    StatusPill(
                        label = stageLabel,
                        containerColor = if (pipelineState is ResumePipelineState.ParseFailed) {
                            MaterialTheme.colorScheme.errorContainer
                        } else {
                            MaterialTheme.colorScheme.primaryContainer
                        },
                        contentColor = if (pipelineState is ResumePipelineState.ParseFailed) {
                            MaterialTheme.colorScheme.onErrorContainer
                        } else {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        }
                    )
                }
            )
        }

        // Upload / Replace Controls
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = {
                        documentPicker.launch(arrayOf("application/pdf", "text/plain"))
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("upload_resume_button")
                ) {
                    Icon(Icons.Outlined.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(if (pipelineState is ResumePipelineState.NoResume) "Upload PDF / TXT" else "Replace File")
                }
                OutlinedButton(
                    onClick = { showPasteEditor = !showPasteEditor },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("paste_resume_toggle_button")
                ) {
                    Icon(Icons.Outlined.EditNote, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(if (showPasteEditor) "Hide Editor" else "Paste Text")
                }
            }
        }

        if (showPasteEditor) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = "Paste Resume Plain Text",
                            style = MaterialTheme.typography.titleSmall
                        )
                        Spacer(Modifier.height(8.dp))
                        OutlinedTextField(
                            value = pastedText,
                            onValueChange = { pastedText = it },
                            placeholder = { Text("Paste your actual resume text here (experience, projects, skills, education)...") },
                            minLines = 5,
                            maxLines = 10,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("paste_resume_input")
                        )
                        Spacer(Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button(
                                onClick = {
                                    onParsePastedText(pastedText)
                                    showPasteEditor = false
                                },
                                enabled = pastedText.trim().length >= 20,
                                modifier = Modifier.testTag("parse_pasted_resume_button")
                            ) {
                                Text("Parse Resume Text")
                            }
                            OutlinedButton(onClick = { pastedText = "" }) {
                                Text("Clear")
                            }
                        }
                    }
                }
            }
        }

        if (resumeError != null) {
            item {
                ErrorBannerCard(
                    message = resumeError,
                    retryLabel = if (pipelineState is ResumePipelineState.AtsReady) "Retry ATS Audit" else null,
                    onRetry = if (pipelineState is ResumePipelineState.AtsReady) onRunAtsAudit else null
                )
            }
        }

        // Strict State Machine View — never renders contradictory states
        item {
            when (pipelineState) {
                ResumePipelineState.NoResume -> {
                    EmptyStateCard(
                        icon = Icons.Outlined.Description,
                        title = "Upload a resume to begin",
                        description = "Select a text-based PDF or plain-text file (or paste text). Career Hub extracts only genuine document text and evaluates ATS alignment against your target role."
                    )
                }

                is ResumePipelineState.Uploading -> {
                    ProcessingCard(
                        title = "Reading ${pipelineState.fileName}...",
                        subtitle = "Loading document bytes securely via Android Storage Access Framework."
                    )
                }

                is ResumePipelineState.Parsing -> {
                    ProcessingCard(
                        title = "Extracting text from ${pipelineState.fileName}...",
                        subtitle = "Decompressing PDF content streams and verifying Unicode readability."
                    )
                }

                is ResumePipelineState.ParseFailed -> {
                    ErrorBannerCard(
                        message = "Parse failed for '${pipelineState.fileName}': ${pipelineState.reason}",
                        retryLabel = "Paste Resume Text Instead",
                        onRetry = { showPasteEditor = true }
                    )
                }

                is ResumePipelineState.Parsed -> {
                    ExtractedResumeCard(
                        extracted = pipelineState.extracted,
                        auditing = false,
                        showAuditCta = true,
                        onRunAudit = onRunAtsAudit,
                        onClear = onClearResume
                    )
                }

                is ResumePipelineState.AtsReady -> {
                    ExtractedResumeCard(
                        extracted = pipelineState.extracted,
                        auditing = pipelineState.auditing,
                        showAuditCta = true,
                        onRunAudit = onRunAtsAudit,
                        onClear = onClearResume
                    )
                }

                is ResumePipelineState.Audited -> {
                    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        ExtractedResumeCard(
                            extracted = pipelineState.extracted,
                            auditing = false,
                            showAuditCta = false,
                            onRunAudit = onRunAtsAudit,
                            onClear = onClearResume
                        )
                        AtsAuditReportCard(
                            audit = pipelineState.audit,
                            onReAudit = onRunAtsAudit
                        )
                    }
                }
            }
        }

        // Historical Audited Resumes (only shown when records exist, never contradicting active parsed state)
        if (savedAudits.isNotEmpty()) {
            item {
                SectionHeader(
                    title = "Saved Audit History",
                    subtitle = "${savedAudits.size} previous ATS evaluations synced to your account"
                )
            }
            items(savedAudits, key = { it.id }) { audit ->
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            ScoreRing(score = audit.atsScore, label = "ATS", size = 60.dp)
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = audit.fileName,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "${audit.targetRole} • ${audit.wordCount} words",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            IconButton(onClick = { onDeleteAudit(audit.id) }) {
                                Icon(
                                    Icons.Outlined.DeleteOutline,
                                    contentDescription = "Delete audit record",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = audit.summary,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ProcessingCard(title: String, subtitle: String) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Row(
            modifier = Modifier.padding(20.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            CircularProgressIndicator(modifier = Modifier.size(28.dp), strokeWidth = 3.dp)
            Spacer(Modifier.width(16.dp))
            Column {
                Text(text = title, style = MaterialTheme.typography.titleSmall)
                Spacer(Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun ExtractedResumeCard(
    extracted: ExtractedResumeData,
    auditing: Boolean,
    showAuditCta: Boolean,
    onRunAudit: () -> Unit,
    onClear: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Icon(
                        Icons.Outlined.CheckCircle,
                        contentDescription = "Parsed",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = extracted.fileName,
                        style = MaterialTheme.typography.titleMedium
                    )
                }
                StatusPill(label = "${extracted.wordCount} words")
            }

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "Email: ${extracted.detectedEmail}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "Phone: ${extracted.detectedPhone}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "Links: ${if (extracted.detectedLinks.isEmpty()) "Not detected" else extracted.detectedLinks.joinToString(", ")}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "Sections: ${if (extracted.detectedSections.isEmpty()) "Not detected" else extracted.detectedSections.joinToString(" · ")}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (extracted.detectedSkills.isNotEmpty()) {
                Text(
                    text = "Detected Technical Keywords (${extracted.detectedSkills.size})",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                TagFlowGroup(
                    items = extracted.detectedSkills,
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                )
            } else {
                Text(
                    text = "Detected Technical Keywords: Not detected",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (showAuditCta) {
                Spacer(Modifier.height(4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = onRunAudit,
                        enabled = !auditing,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("run_ats_audit_button")
                    ) {
                        if (auditing) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                color = MaterialTheme.colorScheme.onPrimary,
                                strokeWidth = 2.dp
                            )
                            Spacer(Modifier.width(8.dp))
                            Text("Auditing...")
                        } else {
                            Icon(Icons.Outlined.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Run AI ATS Audit")
                        }
                    }
                    OutlinedButton(onClick = onClear, enabled = !auditing) {
                        Text("Clear")
                    }
                }
            }
        }
    }
}

@Composable
private fun AtsAuditReportCard(
    audit: ResumeAuditRecord,
    onReAudit: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f))
    ) {
        Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ScoreRing(score = audit.atsScore, label = "ATS", size = 84.dp)
                Spacer(Modifier.width(16.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "ATS Audit Result",
                        style = MaterialTheme.typography.titleLarge
                    )
                    Text(
                        text = "Evaluated for ${audit.targetRole}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = audit.summary,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (audit.matchedKeywords.isNotEmpty()) {
                Text("Matched Keywords", style = MaterialTheme.typography.titleSmall)
                TagFlowGroup(
                    items = audit.matchedKeywords,
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }

            if (audit.missingKeywords.isNotEmpty()) {
                Text("Missing High-Impact Keywords", style = MaterialTheme.typography.titleSmall)
                TagFlowGroup(
                    items = audit.missingKeywords,
                    containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                    contentColor = MaterialTheme.colorScheme.onTertiaryContainer
                )
            }

            if (audit.strengths.isNotEmpty()) {
                Text("Strengths Grounded in Resume", style = MaterialTheme.typography.titleSmall)
                audit.strengths.forEach { item ->
                    Text(
                        text = "• $item",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }

            if (audit.improvements.isNotEmpty()) {
                Text("Actionable Rewrite Recommendations", style = MaterialTheme.typography.titleSmall)
                audit.improvements.forEach { item ->
                    Text(
                        text = "• $item",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }

            FilledTonalButton(onClick = onReAudit, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Outlined.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Re-run ATS Audit")
            }
        }
    }
}
