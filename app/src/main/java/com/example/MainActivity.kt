package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.Route
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.outlined.Route
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.core.configureAppCheck
import com.example.core.signOut
import com.example.data.CareerRepository
import com.example.model.CareerProfile
import com.example.model.UiState
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.HubDashboardScreen
import com.example.ui.screens.InterviewScreen
import com.example.ui.screens.OpenSourceScreen
import com.example.ui.screens.ProfileCalibrationScreen
import com.example.ui.screens.ResumeScreen
import com.example.ui.screens.RoadmapScreen
import com.example.ui.theme.CareerHubTheme
import com.example.viewmodel.CareerHubViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // STEP 1: Configure Firebase App Check with launch intent before UI or ViewModels
        configureAppCheck(this, intent)

        enableEdgeToEdge()
        setContent {
            CareerHubTheme {
                CareerHubApp()
            }
        }
    }
}

private enum class CareerTab(
    val route: String,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    HUB("hub", R.string.nav_hub, Icons.Filled.Dashboard, Icons.Outlined.Dashboard),
    RESUME("resume", R.string.nav_resume, Icons.Filled.Description, Icons.Outlined.Description),
    ROADMAP("roadmap", R.string.nav_roadmap, Icons.Filled.Route, Icons.Outlined.Route),
    OPEN_SOURCE("opensource", R.string.nav_opensource, Icons.Filled.Code, Icons.Outlined.Code),
    INTERVIEW("interview", R.string.nav_interview, Icons.Filled.Forum, Icons.Outlined.Forum)
}

@Composable
fun CareerHubApp() {
    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    val user = currentUser
    if (user == null) {
        AuthScreen(
            onAuthSuccess = { currentUser = Firebase.auth.currentUser }
        )
    } else {
        val uid = user.uid
        key(uid) {
            AuthenticatedWorkspace(
                currentUserId = uid,
                accountEmail = user.email.orEmpty(),
                onSignedOut = { currentUser = null }
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AuthenticatedWorkspace(
    currentUserId: String,
    accountEmail: String,
    onSignedOut: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val viewModel: CareerHubViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                CareerHubViewModel(repository = CareerRepository(context))
            }
        }
    )

    val profileState by viewModel.profileState.collectAsStateWithLifecycle()
    val roadmapState by viewModel.roadmapState.collectAsStateWithLifecycle()
    val resumeAuditsState by viewModel.resumeAuditsState.collectAsStateWithLifecycle()
    val savedReposState by viewModel.savedReposState.collectAsStateWithLifecycle()
    val interviewSessionsState by viewModel.interviewSessionsState.collectAsStateWithLifecycle()
    val resumePipeline by viewModel.resumePipeline.collectAsStateWithLifecycle()
    val resumeError by viewModel.resumeError.collectAsStateWithLifecycle()
    val roadmapGenerating by viewModel.roadmapGenerating.collectAsStateWithLifecycle()
    val openSourceState by viewModel.openSourceState.collectAsStateWithLifecycle()
    val interviewState by viewModel.interviewState.collectAsStateWithLifecycle()
    val snackbarMessage by viewModel.snackbarMessage.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(snackbarMessage) {
        val msg = snackbarMessage
        if (msg != null) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearSnackbar()
        }
    }

    var selectedTab by rememberSaveable { mutableStateOf(CareerTab.HUB) }
    var showProfileCalibration by rememberSaveable { mutableStateOf(false) }

    val activeProfile = (profileState as? UiState.Success)?.data ?: CareerProfile(userId = currentUserId)

    if (showProfileCalibration) {
        ProfileCalibrationScreen(
            profile = activeProfile,
            accountEmail = accountEmail,
            onBack = { showProfileCalibration = false },
            onSaveProfile = { name, status, role, years, bio, gh, skills ->
                viewModel.saveCareerProfile(name, status, role, years, bio, gh, skills)
            },
            onApplyPreset = { preset -> viewModel.applyCareerPreset(preset) },
            onSignOut = {
                signOut(
                    credentialManager = credentialManager,
                    scope = scope,
                    onSignOutComplete = onSignedOut
                )
            }
        )
        return
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavRail = maxWidth >= 600.dp

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            topBar = {
                TopAppBar(
                    title = {
                        Text(
                            text = if (selectedTab == CareerTab.HUB) {
                                stringResource(R.string.app_name)
                            } else {
                                stringResource(selectedTab.labelRes)
                            },
                            style = MaterialTheme.typography.titleLarge
                        )
                    },
                    actions = {
                        IconButton(
                            onClick = { showProfileCalibration = true },
                            modifier = Modifier.testTag("top_bar_profile_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Tune,
                                contentDescription = "Career Profile and Calibration"
                            )
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background
                    )
                )
            },
            bottomBar = {
                if (!useNavRail) {
                    NavigationBar {
                        CareerTab.entries.forEach { tab ->
                            val selected = selectedTab == tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = { selectedTab = tab },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = stringResource(tab.labelRes)
                                    )
                                },
                                label = { Text(stringResource(tab.labelRes)) },
                                modifier = Modifier.testTag("nav_${tab.route}")
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useNavRail) {
                    NavigationRail(modifier = Modifier.fillMaxHeight()) {
                        CareerTab.entries.forEach { tab ->
                            val selected = selectedTab == tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = { selectedTab = tab },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = stringResource(tab.labelRes)
                                    )
                                },
                                label = { Text(stringResource(tab.labelRes)) },
                                modifier = Modifier.testTag("rail_${tab.route}")
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f)) {
                    when (selectedTab) {
                        CareerTab.HUB -> HubDashboardScreen(
                            profileState = profileState,
                            roadmapState = roadmapState,
                            resumeAuditsState = resumeAuditsState,
                            savedReposState = savedReposState,
                            interviewSessionsState = interviewSessionsState,
                            onOpenProfile = { showProfileCalibration = true },
                            onNavigateToResume = { selectedTab = CareerTab.RESUME },
                            onNavigateToRoadmap = { selectedTab = CareerTab.ROADMAP },
                            onNavigateToOpenSource = { selectedTab = CareerTab.OPEN_SOURCE },
                            onNavigateToInterview = { selectedTab = CareerTab.INTERVIEW },
                            onCycleStepStatus = { viewModel.cycleRoadmapStatus(it) }
                        )

                        CareerTab.RESUME -> ResumeScreen(
                            targetRole = activeProfile.targetRole,
                            pipelineState = resumePipeline,
                            resumeError = resumeError,
                            auditsState = resumeAuditsState,
                            onPickFile = { uri -> viewModel.uploadAndParseResumeUri(context, uri) },
                            onParsePastedText = { viewModel.parsePastedResumeText(it) },
                            onRunAtsAudit = { viewModel.runAtsAuditOnParsedResume() },
                            onClearResume = { viewModel.clearCurrentResume() },
                            onDeleteAudit = { viewModel.deleteAuditRecord(it) }
                        )

                        CareerTab.ROADMAP -> RoadmapScreen(
                            targetRole = activeProfile.targetRole,
                            roadmapState = roadmapState,
                            isGenerating = roadmapGenerating,
                            onGenerateAiRoadmap = { viewModel.generateAiRoadmap() },
                            onAddStep = { title, desc, cat, phase, prio, url ->
                                viewModel.addCustomRoadmapStep(title, desc, cat, phase, prio, url)
                            },
                            onCycleStatus = { viewModel.cycleRoadmapStatus(it) },
                            onDeleteStep = { viewModel.deleteRoadmapStep(it) }
                        )

                        CareerTab.OPEN_SOURCE -> OpenSourceScreen(
                            targetRole = activeProfile.targetRole,
                            connectedGitHubUsername = activeProfile.githubUsername,
                            openSourceState = openSourceState,
                            savedReposState = savedReposState,
                            onSearchRepos = { q, cat, sort -> viewModel.searchOpenSourceRepos(q, cat, sort) },
                            onSearchForRole = { viewModel.searchOpenSourceForCurrentRole() },
                            onConnectGitHub = { viewModel.connectAndLoadGitHub(it) },
                            onLoadPortfolio = { viewModel.loadGitHubPortfolio(it) },
                            onRunPortfolioReview = { viewModel.runAiGitHubPortfolioReview() },
                            onSaveRepo = { viewModel.saveRepoToLearningList(it) },
                            onUpdateSavedRepo = { saved, st, notes -> viewModel.updateSavedRepoProgress(saved, st, notes) },
                            onRemoveSavedRepo = { viewModel.removeSavedRepo(it) }
                        )

                        CareerTab.INTERVIEW -> InterviewScreen(
                            targetRole = activeProfile.targetRole,
                            interviewState = interviewState,
                            sessionsState = interviewSessionsState,
                            onSelectTopic = { viewModel.selectInterviewTopic(it) },
                            onGenerateQuestion = { viewModel.generateInterviewQuestion() },
                            onToggleHint = { viewModel.toggleInterviewHint() },
                            onAnswerChange = { viewModel.updateInterviewAnswer(it) },
                            onSubmitAnswer = { viewModel.submitInterviewAnswer() },
                            onDeleteSession = { viewModel.deleteInterviewSession(it) }
                        )
                    }
                }
            }
        }
    }
}
