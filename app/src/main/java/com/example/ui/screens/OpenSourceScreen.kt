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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Bookmark
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.CallSplit
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.GitHubRepoDto
import com.example.model.RepoStudyStatus
import com.example.model.SavedRepo
import com.example.model.UiState
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.ErrorBannerCard
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPill
import com.example.ui.components.TagFlowGroup
import com.example.ui.components.openExternalUrl
import com.example.viewmodel.OpenSourceUiState

private data class OssCategoryPreset(val label: String, val query: String)

private val OSS_PRESETS = listOf(
    OssCategoryPreset("Android / Compose", "topic:jetpack-compose topic:android language:kotlin stars:>500"),
    OssCategoryPreset("Kotlin Libraries", "topic:kotlin language:kotlin stars:>1500"),
    OssCategoryPreset("Good First Issues", "good-first-issues:>5 stars:>1000 archived:false"),
    OssCategoryPreset("AI / ML", "topic:llm OR topic:machine-learning language:python stars:>3000"),
    OssCategoryPreset("Full-Stack", "topic:nextjs OR topic:fullstack language:typescript stars:>2000")
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OpenSourceScreen(
    targetRole: String,
    connectedGitHubUsername: String,
    openSourceState: OpenSourceUiState,
    savedReposState: UiState<List<SavedRepo>>,
    onSearchRepos: (query: String, category: String, sort: String) -> Unit,
    onSearchForRole: () -> Unit,
    onConnectGitHub: (String) -> Unit,
    onLoadPortfolio: (String) -> Unit,
    onRunPortfolioReview: () -> Unit,
    onSaveRepo: (GitHubRepoDto) -> Unit,
    onUpdateSavedRepo: (SavedRepo, RepoStudyStatus, String) -> Unit,
    onRemoveSavedRepo: (String) -> Unit
) {
    val context = LocalContext.current
    var selectedTab by remember { mutableIntStateOf(0) }
    var searchInput by remember { mutableStateOf("") }
    var usernameInput by remember(connectedGitHubUsername) { mutableStateOf(connectedGitHubUsername) }
    var editingSavedRepo by remember { mutableStateOf<SavedRepo?>(null) }

    val savedRepos = (savedReposState as? UiState.Success)?.data.orEmpty()
    val savedRepoIds = remember(savedRepos) { savedRepos.map { it.githubRepoId }.toSet() }

    LaunchedEffect(connectedGitHubUsername, selectedTab) {
        if (selectedTab == 1 && connectedGitHubUsername.isNotBlank()) {
            val currentBundle = (openSourceState.portfolioState as? UiState.Success)?.data
            if (currentBundle == null || !currentBundle.profile.login.equals(connectedGitHubUsername, ignoreCase = true)) {
                onLoadPortfolio(connectedGitHubUsername)
            }
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        PrimaryTabRow(selectedTabIndex = selectedTab) {
            Tab(
                selected = selectedTab == 0,
                onClick = { selectedTab = 0 },
                text = { Text("Discover") },
                modifier = Modifier.testTag("oss_tab_discover")
            )
            Tab(
                selected = selectedTab == 1,
                onClick = { selectedTab = 1 },
                text = { Text("My GitHub") },
                modifier = Modifier.testTag("oss_tab_profile")
            )
            Tab(
                selected = selectedTab == 2,
                onClick = { selectedTab = 2 },
                text = { Text("Saved (${savedRepos.size})") },
                modifier = Modifier.testTag("oss_tab_saved")
            )
        }

        when (selectedTab) {
            0 -> {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    item {
                        SectionHeader(
                            title = "Open-Source Repositories",
                            subtitle = "Live GitHub REST API search for app development & contribution"
                        )
                    }

                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedTextField(
                                value = searchInput,
                                onValueChange = { searchInput = it },
                                placeholder = { Text("Search GitHub (e.g. compose, retrofit, llm)") },
                                singleLine = true,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("github_search_input")
                            )
                            Button(
                                onClick = {
                                    val q = searchInput.trim()
                                    if (q.isNotEmpty()) {
                                        onSearchRepos(q, "Search: $q", openSourceState.searchSort)
                                    }
                                },
                                enabled = searchInput.trim().isNotEmpty(),
                                modifier = Modifier.testTag("github_search_button")
                            ) {
                                Icon(Icons.Outlined.Search, contentDescription = "Search GitHub")
                            }
                        }
                    }

                    item {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            item {
                                FilterChip(
                                    selected = openSourceState.selectedCategoryLabel == targetRole,
                                    onClick = onSearchForRole,
                                    label = { Text("Match: ${targetRole.substringBefore(" /")}") }
                                )
                            }
                            items(OSS_PRESETS) { preset ->
                                FilterChip(
                                    selected = openSourceState.selectedCategoryLabel == preset.label,
                                    onClick = { onSearchRepos(preset.query, preset.label, openSourceState.searchSort) },
                                    label = { Text(preset.label) }
                                )
                            }
                        }
                    }

                    when (val discover = openSourceState.discoverState) {
                        UiState.Loading -> {
                            item {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(28.dp),
                                    horizontalArrangement = Arrangement.Center
                                ) {
                                    CircularProgressIndicator()
                                }
                            }
                        }

                        is UiState.Error -> {
                            item {
                                ErrorBannerCard(
                                    message = discover.message,
                                    retryLabel = "Retry GitHub Search",
                                    onRetry = {
                                        onSearchRepos(
                                            openSourceState.searchQuery.ifBlank { OSS_PRESETS.first().query },
                                            openSourceState.selectedCategoryLabel,
                                            openSourceState.searchSort
                                        )
                                    }
                                )
                            }
                        }

                        is UiState.Success -> {
                            if (discover.data.isEmpty()) {
                                item {
                                    EmptyStateCard(
                                        icon = Icons.Outlined.Code,
                                        title = "No repositories matched",
                                        description = "Try broader keywords or select one of the curated open-source presets above."
                                    )
                                }
                            } else {
                                items(discover.data, key = { it.id }) { repo ->
                                    GitHubRepoCard(
                                        repo = repo,
                                        isSaved = repo.id in savedRepoIds,
                                        onOpenUrl = { openExternalUrl(context, repo.htmlUrl) },
                                        onSave = { onSaveRepo(repo) }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            1 -> {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    item {
                        SectionHeader(
                            title = "GitHub Portfolio",
                            subtitle = if (connectedGitHubUsername.isBlank()) "Status: Not connected" else "Connected: @$connectedGitHubUsername"
                        )
                    }

                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedTextField(
                                value = usernameInput,
                                onValueChange = { usernameInput = it },
                                label = { Text("GitHub Username") },
                                placeholder = { Text("e.g. torvalds, google") },
                                singleLine = true,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("github_username_input")
                            )
                            Button(
                                onClick = { onConnectGitHub(usernameInput) },
                                enabled = usernameInput.trim().isNotEmpty(),
                                modifier = Modifier.testTag("connect_github_button")
                            ) {
                                Text("Fetch")
                            }
                        }
                    }

                    when (val portfolio = openSourceState.portfolioState) {
                        UiState.Loading -> {
                            item {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(28.dp),
                                    horizontalArrangement = Arrangement.Center
                                ) {
                                    CircularProgressIndicator()
                                }
                            }
                        }

                        is UiState.Error -> {
                            item {
                                ErrorBannerCard(
                                    message = portfolio.message,
                                    retryLabel = "Retry",
                                    onRetry = { onLoadPortfolio(usernameInput) }
                                )
                            }
                        }

                        is UiState.Success -> {
                            val bundle = portfolio.data
                            if (bundle == null) {
                                item {
                                    EmptyStateCard(
                                        icon = Icons.Outlined.Code,
                                        title = "GitHub not connected",
                                        description = "Enter your GitHub username above to fetch your real public repositories and generate an AI portfolio readiness review."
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
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                AsyncImage(
                                                    model = bundle.profile.avatarUrl,
                                                    contentDescription = "${bundle.profile.login} avatar",
                                                    contentScale = ContentScale.Crop,
                                                    modifier = Modifier
                                                        .size(56.dp)
                                                        .clip(CircleShape)
                                                )
                                                Spacer(Modifier.width(12.dp))
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(
                                                        text = bundle.profile.name?.takeIf { it.isNotBlank() } ?: bundle.profile.login,
                                                        style = MaterialTheme.typography.titleMedium
                                                    )
                                                    Text(
                                                        text = "@${bundle.profile.login}",
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = MaterialTheme.colorScheme.primary
                                                    )
                                                }
                                                TextButton(onClick = { openExternalUrl(context, bundle.profile.htmlUrl) }) {
                                                    Text("GitHub")
                                                    Spacer(Modifier.width(4.dp))
                                                    Icon(Icons.AutoMirrored.Outlined.OpenInNew, contentDescription = null, modifier = Modifier.size(15.dp))
                                                }
                                            }
                                            if (!bundle.profile.bio.isNullOrBlank()) {
                                                Text(
                                                    text = bundle.profile.bio,
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                StatusPill(label = "${bundle.profile.publicRepos} Public Repos")
                                                StatusPill(label = "${bundle.profile.followers} Followers")
                                                StatusPill(label = "${bundle.profile.following} Following")
                                            }
                                            Button(
                                                onClick = onRunPortfolioReview,
                                                enabled = !openSourceState.portfolioReviewLoading,
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .testTag("ai_github_review_button")
                                            ) {
                                                if (openSourceState.portfolioReviewLoading) {
                                                    CircularProgressIndicator(
                                                        modifier = Modifier.size(18.dp),
                                                        color = MaterialTheme.colorScheme.onPrimary,
                                                        strokeWidth = 2.dp
                                                    )
                                                    Spacer(Modifier.width(8.dp))
                                                    Text("Analyzing Public Repos...")
                                                } else {
                                                    Icon(Icons.Outlined.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                                                    Spacer(Modifier.width(6.dp))
                                                    Text("Run AI Portfolio Readiness Review")
                                                }
                                            }
                                        }
                                    }
                                }

                                if (openSourceState.portfolioReviewError != null) {
                                    item { ErrorBannerCard(message = openSourceState.portfolioReviewError) }
                                }

                                if (openSourceState.portfolioReview != null) {
                                    val review = openSourceState.portfolioReview
                                    item {
                                        Card(
                                            modifier = Modifier.fillMaxWidth(),
                                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f))
                                        ) {
                                            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                                Text("AI Portfolio Review (${targetRole})", style = MaterialTheme.typography.titleMedium)
                                                Text(review.readinessSummary, style = MaterialTheme.typography.bodyMedium)
                                                if (review.strengths.isNotEmpty()) {
                                                    Text("Observed Strengths", style = MaterialTheme.typography.titleSmall)
                                                    review.strengths.forEach { s -> Text("• $s", style = MaterialTheme.typography.bodySmall) }
                                                }
                                                if (review.actionItems.isNotEmpty()) {
                                                    Text("Actionable Improvements", style = MaterialTheme.typography.titleSmall)
                                                    review.actionItems.forEach { a -> Text("• $a", style = MaterialTheme.typography.bodySmall) }
                                                }
                                                if (review.suggestedOpenSourceTopics.isNotEmpty()) {
                                                    Text("Suggested Open-Source Topics", style = MaterialTheme.typography.titleSmall)
                                                    TagFlowGroup(
                                                        items = review.suggestedOpenSourceTopics,
                                                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                                                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }

                                item {
                                    SectionHeader(
                                        title = "Public Repositories (${bundle.repos.size})",
                                        subtitle = "Sorted by most recently updated on GitHub"
                                    )
                                }

                                if (bundle.repos.isEmpty()) {
                                    item {
                                        EmptyStateCard(
                                            icon = Icons.Outlined.Code,
                                            title = "No public repositories found",
                                            description = "This GitHub profile currently has no public repositories."
                                        )
                                    }
                                } else {
                                    items(bundle.repos, key = { it.id }) { repo ->
                                        GitHubRepoCard(
                                            repo = repo,
                                            isSaved = repo.id in savedRepoIds,
                                            onOpenUrl = { openExternalUrl(context, repo.htmlUrl) },
                                            onSave = { onSaveRepo(repo) }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            2 -> {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    item {
                        SectionHeader(
                            title = "Saved Open-Source Watchlist",
                            subtitle = "Track repositories you are studying or contributing to"
                        )
                    }
                    if (savedRepos.isEmpty()) {
                        item {
                            EmptyStateCard(
                                icon = Icons.Outlined.BookmarkBorder,
                                title = "No saved repositories yet",
                                description = "Bookmark open-source repositories from the Discover tab to track architecture study notes and pull requests.",
                                actionLabel = "Discover Open Source",
                                onAction = { selectedTab = 0 }
                            )
                        }
                    } else {
                        items(savedRepos, key = { it.id }) { saved ->
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                            ) {
                                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = saved.fullName,
                                            style = MaterialTheme.typography.titleMedium,
                                            modifier = Modifier.weight(1f),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        IconButton(onClick = { onRemoveSavedRepo(saved.id) }) {
                                            Icon(Icons.Outlined.DeleteOutline, contentDescription = "Remove saved repo")
                                        }
                                    }
                                    if (saved.description.isNotBlank()) {
                                        Text(
                                            text = saved.description,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        if (saved.language.isNotBlank()) StatusPill(label = saved.language)
                                        StatusPill(label = "★ ${saved.stars}")
                                        StatusPill(
                                            label = saved.studyStatusEnum().label,
                                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                                        )
                                    }
                                    if (saved.notes.isNotBlank()) {
                                        Text(
                                            text = "Notes: ${saved.notes}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        FilledTonalButton(
                                            onClick = {
                                                onUpdateSavedRepo(saved, saved.studyStatusEnum().next(), saved.notes)
                                            }
                                        ) {
                                            Text("Next Status")
                                        }
                                        OutlinedButton(onClick = { editingSavedRepo = saved }) {
                                            Icon(Icons.Outlined.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("Notes")
                                        }
                                        TextButton(onClick = { openExternalUrl(context, saved.htmlUrl) }) {
                                            Text("Open")
                                            Spacer(Modifier.width(4.dp))
                                            Icon(Icons.AutoMirrored.Outlined.OpenInNew, contentDescription = null, modifier = Modifier.size(15.dp))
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

    if (editingSavedRepo != null) {
        val repo = editingSavedRepo!!
        var noteText by remember(repo.id) { mutableStateOf(repo.notes) }
        var status by remember(repo.id) { mutableStateOf(repo.studyStatusEnum()) }

        AlertDialog(
            onDismissRequest = { editingSavedRepo = null },
            title = { Text("Study Notes · ${repo.fullName}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        RepoStudyStatus.entries.forEach { st ->
                            FilterChip(
                                selected = status == st,
                                onClick = { status = st },
                                label = { Text(st.label) }
                            )
                        }
                    }
                    OutlinedTextField(
                        value = noteText,
                        onValueChange = { noteText = it },
                        label = { Text("Architecture / Contribution Notes") },
                        minLines = 3,
                        maxLines = 6,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    onUpdateSavedRepo(repo, status, noteText)
                    editingSavedRepo = null
                }) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { editingSavedRepo = null }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun GitHubRepoCard(
    repo: GitHubRepoDto,
    isSaved: Boolean,
    onOpenUrl: () -> Unit,
    onSave: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (!repo.owner?.avatarUrl.isNullOrBlank()) {
                    AsyncImage(
                        model = repo.owner?.avatarUrl,
                        contentDescription = "${repo.owner?.login} avatar",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(32.dp)
                            .clip(CircleShape)
                    )
                    Spacer(Modifier.width(10.dp))
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = repo.fullName.ifBlank { repo.name },
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val licenseLabel = repo.license?.spdxId?.takeIf { it != "NOASSERTION" }
                    Text(
                        text = buildString {
                            append(repo.language ?: "Multi-language")
                            if (licenseLabel != null) append(" · $licenseLabel")
                            if (repo.fork) append(" · Fork")
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = onSave) {
                    Icon(
                        imageVector = if (isSaved) Icons.Outlined.Bookmark else Icons.Outlined.BookmarkBorder,
                        contentDescription = if (isSaved) "Saved repository" else "Save repository",
                        tint = if (isSaved) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (!repo.description.isNullOrBlank()) {
                Text(
                    text = repo.description,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (repo.topics.isNotEmpty()) {
                TagFlowGroup(items = repo.topics.take(5))
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.StarOutline, contentDescription = "Stars", modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.tertiary)
                        Spacer(Modifier.width(3.dp))
                        Text(formatCompactCount(repo.stargazersCount), style = MaterialTheme.typography.labelSmall)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.CallSplit, contentDescription = "Forks", modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.width(3.dp))
                        Text(formatCompactCount(repo.forksCount), style = MaterialTheme.typography.labelSmall)
                    }
                    Text("${repo.openIssuesCount} issues", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                TextButton(onClick = onOpenUrl) {
                    Text("GitHub")
                    Spacer(Modifier.width(4.dp))
                    Icon(Icons.AutoMirrored.Outlined.OpenInNew, contentDescription = "Open on GitHub", modifier = Modifier.size(15.dp))
                }
            }
        }
    }
}

private fun formatCompactCount(count: Int): String = when {
    count >= 1_000_000 -> String.format("%.1fM", count / 1_000_000.0)
    count >= 1_000 -> String.format("%.1fk", count / 1_000.0)
    else -> count.toString()
}
