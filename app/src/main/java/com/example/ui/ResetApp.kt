package com.example.ui

import android.content.Intent
import android.os.SystemClock
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.R
import com.example.data.auth.authStateFlow
import com.example.data.auth.reauthenticateAndDeleteAccount
import com.example.data.auth.signOut
import com.example.data.repository.ResetDataRepository
import com.example.data.repository.UserProfileRepository
import com.example.data.timer.FocusTimerStore
import com.example.ui.components.AccountSyncSheet
import com.example.ui.navigation.ResetDestination
import com.example.ui.screens.AnalyticsScreen
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.CareerScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.DeepFocusScreen
import com.example.ui.screens.FitnessScreen
import com.example.ui.screens.HabitsScreen
import com.example.ui.screens.MindsetScreen
import com.example.ui.screens.SleepScreen
import com.example.ui.state.DeepFocusViewModel
import com.example.ui.state.ProfileUiState
import com.example.ui.state.ResetUiState
import com.example.ui.state.ResetViewModel
import com.example.ui.state.TimerState
import com.example.ui.state.TrackerViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val PrimaryCompactTabs = listOf(
    ResetDestination.Dashboard,
    ResetDestination.Habits,
    ResetDestination.Career,
    ResetDestination.Analytics,
)

@Composable
fun ResetApp(
    auth: FirebaseAuth = Firebase.auth,
) {
    val currentUser by auth.authStateFlow()
        .collectAsStateWithLifecycle(initialValue = auth.currentUser)
    val user = currentUser
    var showAuthScreen by remember { mutableStateOf(false) }

    LaunchedEffect(user?.uid) {
        if (user != null) {
            showAuthScreen = false
        }
    }

    when {
        user != null -> key(user.uid) {
            ResetAuthenticatedApp(user = user)
        }
        showAuthScreen -> AuthScreen(
            onAuthSuccess = { showAuthScreen = false },
            onDismiss = { showAuthScreen = false },
        )
        else -> ResetPreviewApp(
            onOpenSignIn = { showAuthScreen = true },
        )
    }
}

@Composable
private fun ResetPreviewApp(
    onOpenSignIn: () -> Unit,
) {
    var uiState by remember { mutableStateOf(ResetUiState()) }
    var timerState by remember { mutableStateOf(TimerState()) }
    var previewAccumulatedMs by remember { mutableStateOf(0L) }
    var previewStartElapsedMs by remember { mutableStateOf(0L) }
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val signInPrompt = stringResource(R.string.preview_sign_in_prompt)
    val signInAction = stringResource(R.string.preview_sign_in_action)

    LaunchedEffect(timerState.running, previewStartElapsedMs, previewAccumulatedMs) {
        while (timerState.running) {
            val elapsedMs = previewAccumulatedMs + (SystemClock.elapsedRealtime() - previewStartElapsedMs).coerceAtLeast(0L)
            timerState = timerState.copy(elapsedSeconds = (elapsedMs / 1000L).toInt())
            delay(500L)
        }
    }

    val promptSignIn: () -> Unit = {
        scope.launch {
            val result = snackbarHostState.showSnackbar(
                message = signInPrompt,
                actionLabel = signInAction,
                duration = SnackbarDuration.Short,
            )
            if (result == SnackbarResult.ActionPerformed) {
                onOpenSignIn()
            }
        }
    }

    ResetAdaptiveScaffold(
        currentDestination = uiState.currentDestination,
        showAllSectionsSheet = uiState.showAllSectionsSheet,
        snackbarHostState = snackbarHostState,
        onNavigate = { dest ->
            uiState = uiState.copy(currentDestination = dest, showAllSectionsSheet = false)
        },
        onSetAllSectionsSheetVisible = { visible ->
            uiState = uiState.copy(showAllSectionsSheet = visible)
        },
    ) { contentModifier ->
        AnimatedContent(
            targetState = uiState.currentDestination,
            transitionSpec = { fadeIn() togetherWith fadeOut() },
            label = "reset_preview_transition",
            modifier = contentModifier,
        ) { destination ->
            val goHome = { uiState = uiState.copy(currentDestination = ResetDestination.Dashboard) }
            when (destination) {
                ResetDestination.Dashboard -> DashboardScreen(
                    uiState = uiState,
                    profileState = ProfileUiState.Success(null),
                    habits = emptyList(),
                    completions = emptyList(),
                    mindsetEntries = emptyList(),
                    studySessions = emptyList(),
                    fitnessLogs = emptyList(),
                    sleepLogs = emptyList(),
                    onToggleHabit = { _, _, _ -> promptSignIn() },
                    onNavigate = { dest -> uiState = uiState.copy(currentDestination = dest) },
                    onOpenAccountSheet = onOpenSignIn,
                    isPreview = true,
                )
                ResetDestination.Habits -> HabitsScreen(
                    habits = emptyList(),
                    completions = emptyList(),
                    onSaveHabit = { _, _, _, _ -> promptSignIn() },
                    onDeleteHabit = { _ -> promptSignIn() },
                    onToggleComplete = { _, _, _ -> promptSignIn() },
                    onBack = goHome,
                )
                ResetDestination.Mindset -> MindsetScreen(
                    entries = emptyList(),
                    onSaveEntry = { _, _, _, _, _, _, _ -> promptSignIn() },
                    onBack = goHome,
                )
                ResetDestination.Career -> CareerScreen(
                    sessions = emptyList(),
                    dailyGoalMinutes = 60,
                    timerState = timerState,
                    onStartTimer = {
                        if (!timerState.running) {
                            previewStartElapsedMs = SystemClock.elapsedRealtime()
                            timerState = timerState.copy(running = true)
                        }
                    },
                    onPauseTimer = {
                        if (timerState.running) {
                            previewAccumulatedMs += (SystemClock.elapsedRealtime() - previewStartElapsedMs).coerceAtLeast(0L)
                            previewStartElapsedMs = 0L
                            timerState = timerState.copy(
                                running = false,
                                elapsedSeconds = (previewAccumulatedMs / 1000L).toInt(),
                            )
                        }
                    },
                    onResetTimer = {
                        previewAccumulatedMs = 0L
                        previewStartElapsedMs = 0L
                        timerState = TimerState()
                    },
                    onAddSession = { _, _, _, _, _ -> promptSignIn() },
                    onDeleteSession = { _ -> promptSignIn() },
                    onBack = goHome,
                )
                ResetDestination.DeepFocus -> {
                    val previewFocusVm: DeepFocusViewModel = viewModel(
                        key = "deep_focus_preview",
                        factory = viewModelFactory {
                            initializer {
                                val app = checkNotNull(this[APPLICATION_KEY])
                                DeepFocusViewModel(app, repository = null, currentUserId = null)
                            }
                        },
                    )
                    val focusState by previewFocusVm.uiState.collectAsStateWithLifecycle()
                    DeepFocusScreen(
                        uiState = focusState,
                        onRefreshStatus = previewFocusVm::refreshStatus,
                        onSelectDuration = previewFocusVm::setDurationMinutes,
                        onTogglePackage = previewFocusVm::togglePackageSelected,
                        onSetAllowPause = previewFocusVm::setAllowPause,
                        onSetCallsOnlyEnabled = previewFocusVm::setCallsOnlyEnabled,
                        onSetCallerPolicy = previewFocusVm::setCallerPolicy,
                        onSetAllowRepeatCallers = previewFocusVm::setAllowRepeatCallers,
                        onSetAllowAlarms = previewFocusVm::setAllowAlarms,
                        onSetEmergencyContact = previewFocusVm::setEmergencyContact,
                        onAcceptAccessibilityDisclosure = previewFocusVm::acceptAccessibilityDisclosure,
                        onStartNow = previewFocusVm::startNow,
                        onSchedule = previewFocusVm::schedule,
                        onCancelScheduled = previewFocusVm::cancelScheduled,
                        onPause = previewFocusVm::pause,
                        onResume = previewFocusVm::resume,
                        onEndEarly = previewFocusVm::endEarly,
                        onDeleteHistory = {},
                        onBack = goHome,
                        isPreview = true,
                        onRequestSignIn = onOpenSignIn,
                    )
                }
                ResetDestination.Fitness -> FitnessScreen(
                    logs = emptyList(),
                    onAddLog = { _, _, _, _, _ -> promptSignIn() },
                    onDeleteLog = { _ -> promptSignIn() },
                    onBack = goHome,
                )
                ResetDestination.Sleep -> SleepScreen(
                    logs = emptyList(),
                    sleepGoalMinutes = 480,
                    onSaveSleep = { _, _, _, _, _ -> promptSignIn() },
                    onDeleteSleep = { _ -> promptSignIn() },
                    onBack = goHome,
                )
                ResetDestination.Analytics -> AnalyticsScreen(
                    habits = emptyList(),
                    completions = emptyList(),
                    mindsetEntries = emptyList(),
                    studySessions = emptyList(),
                    fitnessLogs = emptyList(),
                    sleepLogs = emptyList(),
                    sleepGoalMinutes = 480,
                    studyGoalMinutes = 60,
                    onBack = goHome,
                )
            }
        }
    }
}

@Composable
private fun ResetAuthenticatedApp(
    user: FirebaseUser,
) {
    val uid = user.uid
    val resetViewModel: ResetViewModel = viewModel(
        key = "profile_$uid",
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY])
                val db = FirebaseFirestore.getInstance(app.getString(R.string.firestore_database_id))
                ResetViewModel(
                    profileRepository = UserProfileRepository(db),
                    currentUserId = uid,
                    signedInUser = user,
                )
            }
        },
    )
    val trackerViewModel: TrackerViewModel = viewModel(
        key = "tracker_$uid",
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY])
                val db = FirebaseFirestore.getInstance(app.getString(R.string.firestore_database_id))
                TrackerViewModel(
                    repository = ResetDataRepository(db),
                    currentUserId = uid,
                    timerStore = FocusTimerStore(app, scopeKey = "user_$uid"),
                )
            }
        },
    )
    val deepFocusViewModel: DeepFocusViewModel = viewModel(
        key = "deep_focus_$uid",
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY])
                val db = FirebaseFirestore.getInstance(app.getString(R.string.firestore_database_id))
                DeepFocusViewModel(
                    application = app,
                    repository = ResetDataRepository(db),
                    currentUserId = uid,
                )
            }
        },
    )

    val uiState by resetViewModel.uiState.collectAsStateWithLifecycle()
    val profileState by resetViewModel.profileState.collectAsStateWithLifecycle()
    val habits by trackerViewModel.habits.collectAsStateWithLifecycle()
    val completions by trackerViewModel.completions.collectAsStateWithLifecycle()
    val mindsetEntries by trackerViewModel.mindsetEntries.collectAsStateWithLifecycle()
    val studySessions by trackerViewModel.studySessions.collectAsStateWithLifecycle()
    val fitnessLogs by trackerViewModel.fitnessLogs.collectAsStateWithLifecycle()
    val sleepLogs by trackerViewModel.sleepLogs.collectAsStateWithLifecycle()
    val timerState by trackerViewModel.timerState.collectAsStateWithLifecycle()
    val syncBanner by trackerViewModel.syncBanner.collectAsStateWithLifecycle()
    val deepFocusState by deepFocusViewModel.uiState.collectAsStateWithLifecycle()
    val feedback by trackerViewModel.feedback.collectAsStateWithLifecycle()
    val errorMessage by trackerViewModel.errorMessage.collectAsStateWithLifecycle()

    var isExportingData by remember { mutableStateOf(false) }
    var isDeletingAccount by remember { mutableStateOf(false) }
    var privacyError by remember { mutableStateOf<String?>(null) }

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(feedback, errorMessage, deepFocusState.feedback, deepFocusState.error) {
        val focusMsg = deepFocusState.error ?: deepFocusState.feedback
        val trackerMsg = errorMessage ?: feedback
        when {
            focusMsg != null -> {
                snackbarHostState.showSnackbar(focusMsg)
                deepFocusViewModel.clearMessages()
            }
            trackerMsg != null -> {
                snackbarHostState.showSnackbar(trackerMsg)
                trackerViewModel.clearMessages()
            }
        }
    }

    val loadedProfile = (profileState as? ProfileUiState.Success)?.profile
    val sleepGoalMinutes = loadedProfile?.sleepGoalMinutes?.toInt() ?: 480
    val studyGoalMinutes = loadedProfile?.dailyStudyGoalMinutes?.toInt() ?: 60

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    ResetAdaptiveScaffold(
        currentDestination = uiState.currentDestination,
        showAllSectionsSheet = uiState.showAllSectionsSheet,
        snackbarHostState = snackbarHostState,
        onNavigate = resetViewModel::navigateTo,
        onSetAllSectionsSheetVisible = resetViewModel::setAllSectionsSheetVisible,
    ) { contentModifier ->
        AnimatedContent(
            targetState = uiState.currentDestination,
            transitionSpec = { fadeIn() togetherWith fadeOut() },
            label = "reset_screen_transition",
            modifier = contentModifier,
        ) { destination ->
            when (destination) {
                ResetDestination.Dashboard -> DashboardScreen(
                    uiState = uiState,
                    profileState = profileState,
                    habits = habits,
                    completions = completions,
                    mindsetEntries = mindsetEntries,
                    studySessions = studySessions,
                    fitnessLogs = fitnessLogs,
                    sleepLogs = sleepLogs,
                    onToggleHabit = trackerViewModel::toggleHabitCompleted,
                    onNavigate = resetViewModel::navigateTo,
                    onOpenAccountSheet = {
                        privacyError = null
                        resetViewModel.setAccountSheetVisible(true)
                    },
                    syncBanner = syncBanner,
                    onRetrySync = trackerViewModel::retrySync,
                )
                ResetDestination.Habits -> HabitsScreen(
                    habits = habits,
                    completions = completions,
                    onSaveHabit = trackerViewModel::saveHabit,
                    onDeleteHabit = trackerViewModel::deleteHabit,
                    onToggleComplete = trackerViewModel::toggleHabitCompleted,
                    onBack = resetViewModel::navigateBackToDashboard,
                )
                ResetDestination.Mindset -> MindsetScreen(
                    entries = mindsetEntries,
                    onSaveEntry = { mood, conf, over, comp, well, impr, refl ->
                        trackerViewModel.saveMindsetEntry(mood, conf, over, comp, well, impr, refl)
                    },
                    onBack = resetViewModel::navigateBackToDashboard,
                )
                ResetDestination.Career -> CareerScreen(
                    sessions = studySessions,
                    dailyGoalMinutes = studyGoalMinutes,
                    timerState = timerState,
                    onStartTimer = trackerViewModel::startTimer,
                    onPauseTimer = trackerViewModel::pauseTimer,
                    onResetTimer = trackerViewModel::resetTimer,
                    onAddSession = { topic, mins, notes, lessonDone, source ->
                        trackerViewModel.addStudySession(topic, mins, notes, lessonDone, source)
                    },
                    onDeleteSession = trackerViewModel::deleteStudySession,
                    onBack = resetViewModel::navigateBackToDashboard,
                )
                ResetDestination.DeepFocus -> DeepFocusScreen(
                    uiState = deepFocusState,
                    onRefreshStatus = deepFocusViewModel::refreshStatus,
                    onSelectDuration = deepFocusViewModel::setDurationMinutes,
                    onTogglePackage = deepFocusViewModel::togglePackageSelected,
                    onSetAllowPause = deepFocusViewModel::setAllowPause,
                    onSetCallsOnlyEnabled = deepFocusViewModel::setCallsOnlyEnabled,
                    onSetCallerPolicy = deepFocusViewModel::setCallerPolicy,
                    onSetAllowRepeatCallers = deepFocusViewModel::setAllowRepeatCallers,
                    onSetAllowAlarms = deepFocusViewModel::setAllowAlarms,
                    onSetEmergencyContact = deepFocusViewModel::setEmergencyContact,
                    onAcceptAccessibilityDisclosure = deepFocusViewModel::acceptAccessibilityDisclosure,
                    onStartNow = deepFocusViewModel::startNow,
                    onSchedule = deepFocusViewModel::schedule,
                    onCancelScheduled = deepFocusViewModel::cancelScheduled,
                    onPause = deepFocusViewModel::pause,
                    onResume = deepFocusViewModel::resume,
                    onEndEarly = deepFocusViewModel::endEarly,
                    onDeleteHistory = deepFocusViewModel::deleteHistorySession,
                    onBack = resetViewModel::navigateBackToDashboard,
                )
                ResetDestination.Fitness -> FitnessScreen(
                    logs = fitnessLogs,
                    onAddLog = { type, title, mins, dist, notes ->
                        trackerViewModel.addFitnessLog(type, title, mins, dist, notes)
                    },
                    onDeleteLog = trackerViewModel::deleteFitnessLog,
                    onBack = resetViewModel::navigateBackToDashboard,
                )
                ResetDestination.Sleep -> SleepScreen(
                    logs = sleepLogs,
                    sleepGoalMinutes = sleepGoalMinutes,
                    onSaveSleep = { bh, bm, wh, wm, notes ->
                        trackerViewModel.saveSleepLog(bh, bm, wh, wm, notes)
                    },
                    onDeleteSleep = trackerViewModel::deleteSleepLog,
                    onBack = resetViewModel::navigateBackToDashboard,
                )
                ResetDestination.Analytics -> AnalyticsScreen(
                    habits = habits,
                    completions = completions,
                    mindsetEntries = mindsetEntries,
                    studySessions = studySessions,
                    fitnessLogs = fitnessLogs,
                    sleepLogs = sleepLogs,
                    sleepGoalMinutes = sleepGoalMinutes,
                    studyGoalMinutes = studyGoalMinutes,
                    onBack = resetViewModel::navigateBackToDashboard,
                )
            }
        }
    }

    if (uiState.showAccountSheet) {
        val displayName = loadedProfile?.displayName?.takeIf { it.isNotBlank() }
            ?: user.displayName?.takeIf { it.isNotBlank() }
            ?: "RESET User"
        AccountSyncSheet(
            displayName = displayName,
            email = loadedProfile?.email ?: user.email,
            profileState = profileState,
            isSavingGoals = uiState.isSavingGoals,
            goalMessage = uiState.goalMessage,
            goalError = uiState.goalError,
            onSaveGoals = resetViewModel::updateGoals,
            onSignOut = {
                resetViewModel.setAccountSheetVisible(false)
                signOut(credentialManager = credentialManager, scope = scope)
            },
            onDismiss = {
                privacyError = null
                resetViewModel.setAccountSheetVisible(false)
            },
            isExportingData = isExportingData,
            isDeletingAccount = isDeletingAccount,
            privacyError = privacyError,
            onExportData = {
                privacyError = null
                isExportingData = true
                scope.launch {
                    val result = trackerViewModel.exportAllUserDataJson()
                    isExportingData = false
                    result.fold(
                        onSuccess = { json ->
                            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                type = "application/json"
                                putExtra(Intent.EXTRA_SUBJECT, "RESET Data Export")
                                putExtra(Intent.EXTRA_TEXT, json)
                            }
                            runCatching {
                                context.startActivity(Intent.createChooser(shareIntent, "Export RESET data"))
                            }.onFailure {
                                privacyError = "No app available to share exported data."
                            }
                        },
                        onFailure = { error ->
                            privacyError = error.localizedMessage ?: "Failed to export data."
                        },
                    )
                }
            },
            onDeleteAccount = {
                privacyError = null
                isDeletingAccount = true
                reauthenticateAndDeleteAccount(
                    context = context,
                    credentialManager = credentialManager,
                    scope = scope,
                    deleteCloudData = trackerViewModel::deleteAllUserData,
                    onSuccess = {
                        isDeletingAccount = false
                        resetViewModel.setAccountSheetVisible(false)
                    },
                    onError = { message ->
                        isDeletingAccount = false
                        privacyError = message
                    },
                    onCancelled = {
                        isDeletingAccount = false
                    },
                )
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ResetAdaptiveScaffold(
    currentDestination: ResetDestination,
    showAllSectionsSheet: Boolean,
    snackbarHostState: SnackbarHostState,
    onNavigate: (ResetDestination) -> Unit,
    onSetAllSectionsSheetVisible: (Boolean) -> Unit,
    content: @Composable (Modifier) -> Unit,
) {
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        val useRail = maxWidth >= 600.dp

        if (useRail) {
            Scaffold(
                containerColor = MaterialTheme.colorScheme.background,
                snackbarHost = { SnackbarHost(snackbarHostState) },
                contentWindowInsets = WindowInsets.safeDrawing,
            ) { innerPadding ->
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                ) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.fillMaxHeight(),
                        header = {
                            Box(
                                modifier = Modifier
                                    .padding(vertical = 12.dp)
                                    .size(38.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(MaterialTheme.colorScheme.primaryContainer),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = "R",
                                    style = MaterialTheme.typography.titleLarge,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                        },
                    ) {
                        ResetDestination.entries.forEach { dest ->
                            val selected = currentDestination == dest
                            NavigationRailItem(
                                selected = selected,
                                onClick = { onNavigate(dest) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = stringResource(dest.labelRes),
                                    )
                                },
                                label = {
                                    Text(
                                        text = stringResource(dest.labelRes),
                                        style = MaterialTheme.typography.labelSmall,
                                        maxLines = 1,
                                    )
                                },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = MaterialTheme.colorScheme.primary,
                                    selectedTextColor = MaterialTheme.colorScheme.onSurface,
                                    indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                ),
                                modifier = Modifier.testTag("rail_${dest.route}"),
                            )
                        }
                    }
                    Box(
                        modifier = Modifier
                            .width(1.dp)
                            .fillMaxHeight()
                            .background(MaterialTheme.colorScheme.outline),
                    )
                    content(Modifier.weight(1f))
                }
            }
        } else {
            Scaffold(
                containerColor = MaterialTheme.colorScheme.background,
                snackbarHost = { SnackbarHost(snackbarHostState) },
                contentWindowInsets = WindowInsets.safeDrawing,
                bottomBar = {
                    Column {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(1.dp)
                                .background(MaterialTheme.colorScheme.outline),
                        )
                        NavigationBar(
                            containerColor = MaterialTheme.colorScheme.surface,
                            windowInsets = WindowInsets.navigationBars,
                            tonalElevation = 0.dp,
                        ) {
                            PrimaryCompactTabs.forEach { dest ->
                                val selected = currentDestination == dest
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = { onNavigate(dest) },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                            contentDescription = stringResource(dest.labelRes),
                                        )
                                    },
                                    label = {
                                        Text(
                                            text = stringResource(dest.labelRes),
                                            style = MaterialTheme.typography.labelSmall,
                                            maxLines = 1,
                                        )
                                    },
                                    colors = NavigationBarItemDefaults.colors(
                                        selectedIconColor = MaterialTheme.colorScheme.primary,
                                        selectedTextColor = MaterialTheme.colorScheme.onSurface,
                                        indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                        unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                        unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    ),
                                    modifier = Modifier.testTag("nav_${dest.route}"),
                                )
                            }
                            val isMoreActive = currentDestination !in PrimaryCompactTabs
                            NavigationBarItem(
                                selected = isMoreActive,
                                onClick = { onSetAllSectionsSheetVisible(true) },
                                icon = {
                                    Icon(
                                        imageVector = if (isMoreActive) Icons.Rounded.GridView else Icons.Outlined.GridView,
                                        contentDescription = stringResource(R.string.nav_more),
                                    )
                                },
                                label = {
                                    Text(
                                        text = stringResource(R.string.nav_more),
                                        style = MaterialTheme.typography.labelSmall,
                                        maxLines = 1,
                                    )
                                },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = MaterialTheme.colorScheme.primary,
                                    selectedTextColor = MaterialTheme.colorScheme.onSurface,
                                    indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                ),
                                modifier = Modifier.testTag("nav_more"),
                            )
                        }
                    }
                },
            ) { innerPadding ->
                content(Modifier.fillMaxSize().padding(innerPadding))
            }
        }
    }

    if (showAllSectionsSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { onSetAllSectionsSheetVisible(false) },
            sheetState = sheetState,
            containerColor = MaterialTheme.colorScheme.surface,
            contentColor = MaterialTheme.colorScheme.onSurface,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(R.string.more_sections_title),
                        style = MaterialTheme.typography.titleLarge,
                    )
                    IconButton(onClick = { onSetAllSectionsSheetVisible(false) }) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = stringResource(R.string.close_sheet_cd),
                        )
                    }
                }
                ResetDestination.entries.forEach { dest ->
                    val selected = currentDestination == dest
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(MaterialTheme.shapes.medium)
                            .clickable { onNavigate(dest) }
                            .testTag("sheet_${dest.route}"),
                        shape = MaterialTheme.shapes.medium,
                        color = if (selected) MaterialTheme.colorScheme.primaryContainer
                        else MaterialTheme.colorScheme.surfaceVariant,
                        border = BorderStroke(
                            1.dp,
                            if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)
                            else MaterialTheme.colorScheme.outline,
                        ),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            Icon(
                                imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                contentDescription = stringResource(dest.labelRes),
                                tint = if (selected) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                text = stringResource(dest.labelRes),
                                style = MaterialTheme.typography.titleMedium,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }
        }
    }
}
