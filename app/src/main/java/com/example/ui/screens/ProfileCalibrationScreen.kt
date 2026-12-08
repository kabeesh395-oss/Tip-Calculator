package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.CloudDone
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.CAREER_STATUS_OPTIONS
import com.example.model.CareerProfile
import com.example.model.CareerTargetPreset
import com.example.model.CareerTargetPresets
import com.example.model.SkillItem
import com.example.model.SkillLevel
import com.example.ui.components.SectionHeader

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ProfileCalibrationScreen(
    profile: CareerProfile,
    accountEmail: String,
    onBack: () -> Unit,
    onSaveProfile: (
        displayName: String,
        currentStatus: String,
        targetRole: String,
        experienceYears: Int,
        bio: String,
        githubUsername: String,
        skills: List<SkillItem>
    ) -> Unit,
    onApplyPreset: (CareerTargetPreset) -> Unit,
    onSignOut: () -> Unit
) {
    BackHandler(onBack = onBack)

    var displayName by remember(profile.id, profile.displayName) { mutableStateOf(profile.displayName) }
    var currentStatus by remember(profile.id, profile.currentStatus) { mutableStateOf(profile.currentStatus.ifBlank { CAREER_STATUS_OPTIONS.first() }) }
    var targetRole by remember(profile.id, profile.targetRole) { mutableStateOf(profile.targetRole) }
    var experienceYearsText by remember(profile.id, profile.experienceYears) { mutableStateOf(profile.experienceYears.toString()) }
    var bio by remember(profile.id, profile.bio) { mutableStateOf(profile.bio) }
    var githubUsername by remember(profile.id, profile.githubUsername) { mutableStateOf(profile.githubUsername) }
    var skills by remember(profile.id, profile.skills) { mutableStateOf(profile.parsedSkills()) }

    var newSkillName by remember { mutableStateOf("") }
    var newSkillLevel by remember { mutableStateOf(SkillLevel.INTERMEDIATE) }
    var pendingPreset by remember { mutableStateOf<CareerTargetPreset?>(null) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.profile_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("profile_back_button")) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Navigate back")
                    }
                }
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            // 1. Career Target Presets
            item {
                SectionHeader(
                    title = "Career Target Presets",
                    subtitle = "Tap a preset to inspect what changes before applying — existing unrelated data is never overwritten."
                )
                Spacer(Modifier.height(10.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(CareerTargetPresets.all, key = { it.id }) { preset ->
                        val isCurrent = targetRole.equals(preset.title, ignoreCase = true)
                        Card(
                            onClick = { pendingPreset = preset },
                            colors = CardDefaults.cardColors(
                                containerColor = if (isCurrent) {
                                    MaterialTheme.colorScheme.primaryContainer
                                } else {
                                    MaterialTheme.colorScheme.surface
                                }
                            ),
                            border = BorderStroke(
                                1.dp,
                                if (isCurrent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                            ),
                            modifier = Modifier
                                .width(230.dp)
                                .testTag("preset_${preset.id}")
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Text(
                                    text = preset.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = if (isCurrent) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
                                )
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = preset.subtitle,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (isCurrent) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            // 2. Career Background & Target Fields
            item {
                SectionHeader(
                    title = "Career Background & Target",
                    subtitle = "Used to calibrate ATS resume audits, roadmaps, and interviews"
                )
                Spacer(Modifier.height(10.dp))
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        OutlinedTextField(
                            value = displayName,
                            onValueChange = { displayName = it },
                            label = { Text("Display Name") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Text("Current Stage", style = MaterialTheme.typography.labelMedium)
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            CAREER_STATUS_OPTIONS.forEach { option ->
                                FilterChip(
                                    selected = currentStatus == option,
                                    onClick = { currentStatus = option },
                                    label = { Text(option) }
                                )
                            }
                        }
                        OutlinedTextField(
                            value = targetRole,
                            onValueChange = { targetRole = it },
                            label = { Text("Target Role") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedTextField(
                                value = experienceYearsText,
                                onValueChange = { value -> experienceYearsText = value.filter { it.isDigit() }.take(2) },
                                label = { Text("Years Exp.") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                modifier = Modifier.weight(0.38f)
                            )
                            OutlinedTextField(
                                value = githubUsername,
                                onValueChange = { githubUsername = it },
                                label = { Text("GitHub Username") },
                                placeholder = { Text("Optional") },
                                singleLine = true,
                                modifier = Modifier.weight(0.62f)
                            )
                        }
                        OutlinedTextField(
                            value = bio,
                            onValueChange = { bio = it },
                            label = { Text("Career Summary / Focus") },
                            minLines = 2,
                            maxLines = 4,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }

            // 3. Skill Calibration
            item {
                SectionHeader(
                    title = "Skill Calibration (${skills.size})",
                    subtitle = "Tap a skill chip to cycle proficiency level, or tap X to remove"
                )
                Spacer(Modifier.height(10.dp))
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedTextField(
                                value = newSkillName,
                                onValueChange = { newSkillName = it },
                                label = { Text("Add Skill") },
                                placeholder = { Text("e.g. Jetpack Compose, SQL") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            FilledTonalButton(
                                onClick = {
                                    val clean = newSkillName.trim()
                                    if (clean.isNotEmpty() && skills.none { it.name.equals(clean, ignoreCase = true) }) {
                                        skills = (skills + SkillItem(clean, newSkillLevel)).take(40)
                                        newSkillName = ""
                                    }
                                },
                                enabled = newSkillName.trim().isNotEmpty()
                            ) {
                                Icon(Icons.Outlined.Add, contentDescription = "Add skill")
                            }
                        }

                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(SkillLevel.entries) { lvl ->
                                FilterChip(
                                    selected = newSkillLevel == lvl,
                                    onClick = { newSkillLevel = lvl },
                                    label = { Text(lvl.label) }
                                )
                            }
                        }

                        if (skills.isEmpty()) {
                            Text(
                                text = "No skills calibrated yet. Add skills above or apply a Career Target Preset.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                skills.forEach { item ->
                                    InputChip(
                                        selected = true,
                                        onClick = {
                                            val nextLevel = SkillLevel.entries[(item.level.ordinal + 1) % SkillLevel.entries.size]
                                            skills = skills.map { if (it.name == item.name) it.copy(level = nextLevel) else it }
                                        },
                                        label = { Text("${item.name} · ${item.level.label}") },
                                        trailingIcon = {
                                            IconButton(
                                                onClick = { skills = skills.filterNot { it.name == item.name } },
                                                modifier = Modifier.size(18.dp)
                                            ) {
                                                Icon(Icons.Outlined.Close, contentDescription = "Remove ${item.name}", modifier = Modifier.size(14.dp))
                                            }
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Save Button
            item {
                Button(
                    onClick = {
                        onSaveProfile(
                            displayName,
                            currentStatus,
                            targetRole.ifBlank { "Software Engineer" },
                            experienceYearsText.toIntOrNull() ?: 0,
                            bio,
                            githubUsername,
                            skills
                        )
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("save_profile_button")
                ) {
                    Icon(Icons.Outlined.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Save Career Profile")
                }
            }

            // Compact, Non-Dominating Account & Cloud Sync Footer
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Icon(
                                Icons.Outlined.CloudDone,
                                contentDescription = "Cloud Synced",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(Modifier.width(10.dp))
                            Column {
                                Text("Cloud Sync Active", style = MaterialTheme.typography.labelLarge)
                                Text(
                                    text = accountEmail.ifBlank { "Signed in with Google" },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        OutlinedButton(
                            onClick = onSignOut,
                            modifier = Modifier.testTag("sign_out_button")
                        ) {
                            Icon(Icons.AutoMirrored.Outlined.Logout, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(stringResource(R.string.sign_out))
                        }
                    }
                }
            }
        }
    }

    if (pendingPreset != null) {
        val preset = pendingPreset!!
        AlertDialog(
            onDismissRequest = { pendingPreset = null },
            title = { Text("Apply '${preset.title}' Preset?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(preset.impactSummary, style = MaterialTheme.typography.bodyMedium)
                    Text(
                        text = "Unchanged: Your resume audits, GitHub link, saved open-source repositories, and interview history remain untouched.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    onApplyPreset(preset)
                    pendingPreset = null
                }) {
                    Text("Apply Preset")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingPreset = null }) { Text("Cancel") }
            }
        )
    }
}
