package com.example

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Insights
import androidx.compose.material.icons.outlined.Insights
import com.example.ui.screens.ProgressScreen
import com.example.ui.viewmodel.ProgressViewModel
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navDeepLink
import dagger.hilt.android.AndroidEntryPoint
import com.example.ui.viewmodel.BlitzViewModel
import com.example.ui.viewmodel.VoiceComparisonViewModel
import com.example.ui.viewmodel.ReviewViewModel
import com.example.ui.viewmodel.ReviewSessionState
import com.example.ui.screens.ReviewScreen
import com.example.ui.screens.FreeTalkScreen
import com.example.ui.viewmodel.FreeTalkViewModel
import com.example.ui.viewmodel.FreeTalkState
import com.example.ai.configureAppCheck
import com.example.data.LessonCatalog
import com.example.model.SessionMode
import com.example.security.BiometricAuthHelper
import com.example.ui.screens.BiometricLockOverlay
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.LessonSummaryScreen
import com.example.ui.screens.LightningBlitzScreen
import com.example.ui.screens.OnboardingScreen
import com.example.ui.screens.PracticeTurnScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.VoiceComparisonScreen
import com.example.ui.theme.HablaYaTheme
import com.example.ui.motion.rememberReducedMotion
import com.example.ui.viewmodel.HablaYaViewModel
import com.example.ui.viewmodel.PracticeSessionState
import com.example.ui.viewmodel.BlitzGameState

private enum class TopDestination(
    val route: String,
    val labelEs: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    HOME("home", "Mapa", Icons.Filled.Explore, Icons.Outlined.Explore),
    PROGRESS("progress", "Progreso", Icons.Filled.Insights, Icons.Outlined.Insights),
    VOICES("voices", "Voces", Icons.Filled.GraphicEq, Icons.Outlined.GraphicEq),
    SETTINGS("settings", "Ajustes", Icons.Filled.Settings, Icons.Outlined.Settings)
}

@AndroidEntryPoint
class MainActivity : FragmentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // STEP 1: Configure Firebase App Check with launch intent before UI or ViewModels.
        configureAppCheck(this, intent)

        enableEdgeToEdge()

        setContent {
            val viewModel: HablaYaViewModel = hiltViewModel()
            val blitzViewModel: BlitzViewModel = hiltViewModel()
            val voiceViewModel: VoiceComparisonViewModel = hiltViewModel()
            val reviewViewModel: ReviewViewModel = hiltViewModel()
            val reviewSession by reviewViewModel.session.collectAsStateWithLifecycle()
            val freeTalkViewModel: FreeTalkViewModel = hiltViewModel()
            val freeTalk by freeTalkViewModel.state.collectAsStateWithLifecycle()
            val preferences by viewModel.preferences.collectAsStateWithLifecycle()
            val progressMap by viewModel.progressMap.collectAsStateWithLifecycle()
            val allLessons by viewModel.allLessons.collectAsStateWithLifecycle()
            val isSyncing by viewModel.isSyncing.collectAsStateWithLifecycle()
            val selectedLevel by viewModel.selectedLevel.collectAsStateWithLifecycle()
            val sessionState by viewModel.sessionState.collectAsStateWithLifecycle()
            val blitzState by blitzViewModel.blitzState.collectAsStateWithLifecycle()
            val speechState by viewModel.speechState.collectAsStateWithLifecycle()
            val dictationState by viewModel.dictationState.collectAsStateWithLifecycle()
            val voiceComparisonState by voiceViewModel.voiceComparisonState.collectAsStateWithLifecycle()
            val pendingSyncCount by viewModel.pendingSyncCount.collectAsStateWithLifecycle()
            val isUnlocked by viewModel.isUnlocked.collectAsStateWithLifecycle()
            val isLockResolved by viewModel.isLockResolved.collectAsStateWithLifecycle()
            val isOnline by viewModel.isOnline.collectAsStateWithLifecycle()
            val showOnboarding by viewModel.showOnboarding.collectAsStateWithLifecycle()

            LifecycleEventEffect(Lifecycle.Event.ON_STOP) { viewModel.onAppBackgrounded() }
            LifecycleEventEffect(Lifecycle.Event.ON_START) { viewModel.onAppForegrounded() }

            var biometricError by remember { mutableStateOf<String?>(null) }

            val triggerBiometricPrompt = {
                BiometricAuthHelper.authenticate(
                    activity = this@MainActivity,
                    onSuccess = {
                        biometricError = null
                        viewModel.unlockApp()
                    },
                    onError = { err -> biometricError = err }
                )
            }

            LaunchedEffect(isUnlocked, isLockResolved) {
                if (isLockResolved && !isUnlocked) {
                    triggerBiometricPrompt()
                }
            }

            HablaYaTheme(themeMode = preferences.themeMode) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    if (!isLockResolved) {
                        // Persisted lock setting not read yet: show only the background so
                        // protected content never flashes before the lock engages.
                    } else if (!isUnlocked) {
                        BiometricLockOverlay(
                            errorMessage = biometricError,
                            onRequestAuth = triggerBiometricPrompt
                        )
                    } else {
                        // Keep the last non-null state so the *exiting* screen can still render
                        // its content while it animates out.
                        var lastBlitz by remember { mutableStateOf<BlitzGameState?>(null) }
                        var lastReview by remember { mutableStateOf<ReviewSessionState?>(null) }
                        var lastFreeTalk by remember { mutableStateOf<FreeTalkState?>(null) }
                        freeTalk?.let { lastFreeTalk = it }
                        reviewSession?.let { lastReview = it }
                        var lastSession by remember { mutableStateOf<PracticeSessionState?>(null) }
                        blitzState?.let { lastBlitz = it }
                        sessionState?.let { lastSession = it }

                        val rootScreen = when {
                            showOnboarding -> RootScreen.ONBOARDING
                            reviewSession != null -> RootScreen.REVIEW
                            freeTalk != null -> RootScreen.FREE_TALK
                            blitzState != null -> RootScreen.BLITZ
                            sessionState?.completionResult != null -> RootScreen.SUMMARY
                            sessionState != null -> RootScreen.PRACTICE
                            else -> RootScreen.TABS
                        }
                        val reducedMotion = rememberReducedMotion()

                        AnimatedContent(
                            targetState = rootScreen,
                            transitionSpec = {
                                if (reducedMotion) {
                                    fadeIn(tween(120)) togetherWith fadeOut(tween(120))
                                } else if (targetState.depth > initialState.depth) {
                                    (slideInHorizontally(tween(320)) { it / 3 } + fadeIn(tween(240))) togetherWith
                                        (slideOutHorizontally(tween(320)) { -it / 6 } + fadeOut(tween(200)))
                                } else {
                                    (slideInHorizontally(tween(320)) { -it / 6 } + fadeIn(tween(240))) togetherWith
                                        (slideOutHorizontally(tween(320)) { it / 3 } + fadeOut(tween(200)))
                                }
                            },
                            label = "root_navigation"
                        ) { screen ->
                        val activeBlitz = lastBlitz
                        val activeSession = lastSession
                        when {
                            screen == RootScreen.ONBOARDING -> {
                                OnboardingScreen(
                                    onFinish = { level, goal -> viewModel.completeOnboarding(level, goal) },
                                    modifier = Modifier.fillMaxSize()
                                )
                            }

                            screen == RootScreen.FREE_TALK && lastFreeTalk != null -> {
                                FreeTalkScreen(
                                    state = lastFreeTalk!!,
                                    dictationState = dictationState,
                                    isInlineSpeechSupported = freeTalkViewModel.isInlineSpeechSupported(),
                                    onClose = { freeTalkViewModel.close() },
                                    onInputChange = { freeTalkViewModel.updateInput(it) },
                                    onSwitchMode = { freeTalkViewModel.switchInputMode(it) },
                                    onStartDictation = { freeTalkViewModel.startDictation() },
                                    onStopDictation = { freeTalkViewModel.stopDictation() },
                                    onSend = { freeTalkViewModel.send() },
                                    onRetry = { freeTalkViewModel.retry() },
                                    onPlayLine = { freeTalkViewModel.playLine(it) }
                                )
                            }

                            screen == RootScreen.REVIEW && lastReview != null -> {
                                ReviewScreen(
                                    state = lastReview!!,
                                    dictationState = dictationState,
                                    isInlineSpeechSupported = reviewViewModel.isInlineSpeechSupported(),
                                    onClose = { reviewViewModel.close() },
                                    onSwitchMode = { reviewViewModel.switchInputMode(it) },
                                    onInputChange = { reviewViewModel.updateInput(it) },
                                    onStartDictation = { reviewViewModel.startDictation() },
                                    onStopDictation = { reviewViewModel.stopDictation() },
                                    onPlayContext = { reviewViewModel.playContext() },
                                    onPlayTarget = { reviewViewModel.playTarget() },
                                    onPlayChunk = { reviewViewModel.playChunk(it) },
                                    onCheck = { reviewViewModel.check() },
                                    onNext = { reviewViewModel.next() }
                                )
                            }

                            screen == RootScreen.BLITZ && activeBlitz != null -> {
                                LightningBlitzScreen(
                                    state = activeBlitz,
                                    bestScore = preferences.blitzBestScore,
                                    dictationState = dictationState,
                                    onClose = { blitzViewModel.closeBlitz() },
                                    onPlayAgain = { blitzViewModel.startBlitzGame() },
                                    onPlayAudio = { blitzViewModel.playCurrentBlitzAudio() },
                                    onSelectOption = { blitzViewModel.answerBlitzOption(it) },
                                    onToggleFreeMode = { blitzViewModel.toggleBlitzFreeInput(it) },
                                    onUpdateFreeText = { blitzViewModel.updateBlitzFreeText(it) },
                                    onStartDictation = { blitzViewModel.startBlitzDictation() },
                                    onSubmitFreeAnswer = { blitzViewModel.submitBlitzFreeAnswer() }
                                )
                            }

                            screen == RootScreen.SUMMARY && activeSession?.completionResult != null -> {
                                LessonSummaryScreen(
                                    result = activeSession.completionResult,
                                    onPlayPhrase = { viewModel.playPocketPhrase(it) },
                                    onTryVariant = {
                                        viewModel.startSession(
                                            lessonId = activeSession.lesson.id,
                                            mode = SessionMode.REVIEW,
                                            resumeSavedTurn = false
                                        )
                                    },
                                    onReturnHome = { viewModel.closeSession() },
                                    isOnline = isOnline,
                                    onContinueTalking = if (freeTalkViewModel.isTutorAvailable) {
                                        { freeTalkViewModel.start(activeSession.lesson, activeSession.mode) }
                                    } else {
                                        null
                                    }
                                )
                            }

                            screen == RootScreen.PRACTICE && activeSession != null -> {
                                PracticeTurnScreen(
                                    session = activeSession,
                                    speechState = speechState,
                                    dictationState = dictationState,
                                    isOnline = isOnline,
                                    onBack = { viewModel.closeSession() },
                                    onPlayPartnerPhrase = { slow -> viewModel.playPartnerPhrase(slow) },
                                    onPlayReaction = { viewModel.playCharacterReaction() },
                                    onPlayModelExample = { ex -> viewModel.playModelExample(ex) },
                                    onSwitchInputMode = { mode -> viewModel.switchInputMode(mode) },
                                    onUpdateAnswerText = { text -> viewModel.updateAnswerText(text) },
                                    onAppendSpark = { spark -> viewModel.appendStarterSpark(spark) },
                                    onToggleEditTranscript = { edit -> viewModel.toggleEditTranscript(edit) },
                                    onRevealHint = { viewModel.revealNextHint() },
                                    onPlayChunk = { viewModel.playPhraseChunk(it) },
                                    onTogglePartnerTranslation = { viewModel.togglePartnerTranslation() },
                                    onStartDictation = { viewModel.startDictation() },
                                    onStopDictation = { viewModel.stopDictation() },
                                    isInlineSpeechSupported = viewModel.isInlineSpeechSupported(),
                                    buildSpeechIntent = { viewModel.buildSpeechRecognitionIntent() },
                                    onExternalSpeechResults = { matches -> viewModel.onExternalSpeechResults(matches) },
                                    onExternalSpeechError = { msg -> viewModel.onExternalSpeechError(msg) },
                                    onSelectAlternative = { alt -> viewModel.selectDictationAlternative(alt) },
                                    onRetryDictation = { viewModel.clearDictationAndRetry() },
                                    onSubmitAnswer = { viewModel.submitAnswer() },
                                    onConsultAiTutor = { viewModel.requestAiTutorEvaluation() },
                                    onEditAfterFeedback = { viewModel.editMyAnswerAfterFeedback() },
                                    onAdvanceOrFinish = { viewModel.advanceTurnOrFinish() }
                                )
                            }

                            else -> {
                                MainTabbedShell(
                                    viewModel = viewModel,
                                    blitzViewModel = blitzViewModel,
                                    voiceViewModel = voiceViewModel,
                    reviewViewModel = reviewViewModel,
                                    allLessons = allLessons,
                                    isSyncing = isSyncing,
                                    preferences = preferences,
                                    progressMap = progressMap,
                                    selectedLevel = selectedLevel,
                                    speechState = speechState,
                                    voiceComparisonState = voiceComparisonState,
                                    pendingSyncCount = pendingSyncCount,
                                    isOnline = isOnline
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

/** Root destinations; [depth] decides the slide direction of the transition. */
private enum class RootScreen(val depth: Int) {
    ONBOARDING(-1),
    TABS(0),
    PRACTICE(1),
    REVIEW(1),
    BLITZ(1),
    SUMMARY(2),
    FREE_TALK(3)
}

/** Animated, screen-reader-announced banner shown while the device has no connectivity. */
@Composable
private fun OfflineBanner(visible: Boolean, pendingSyncCount: Int) {
    AnimatedVisibility(
        visible = visible,
        enter = expandVertically() + fadeIn(),
        exit = shrinkVertically() + fadeOut()
    ) {
        Surface(
            color = MaterialTheme.colorScheme.inverseSurface,
            contentColor = MaterialTheme.colorScheme.inverseOnSurface,
            modifier = Modifier
                .fillMaxWidth()
                .semantics { liveRegion = LiveRegionMode.Polite }
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Filled.CloudOff,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = if (pendingSyncCount > 0) {
                        "Sin conexión · $pendingSyncCount avance(s) se sincronizarán al volver"
                    } else {
                        "Sin conexión · puedes seguir practicando, tu progreso se guarda"
                    },
                    style = MaterialTheme.typography.labelMedium
                )
            }
        }
    }
}

@Composable
private fun MainTabbedShell(
    viewModel: HablaYaViewModel,
    blitzViewModel: BlitzViewModel,
    voiceViewModel: VoiceComparisonViewModel,
    reviewViewModel: ReviewViewModel,
    allLessons: List<com.example.model.Lesson>,
    isSyncing: Boolean,
    preferences: com.example.data.local.UserPreferences,
    progressMap: Map<String, com.example.model.LessonProgressSummary>,
    selectedLevel: com.example.model.CefrLevel,
    speechState: com.example.speech.SpeechPlaybackState,
    voiceComparisonState: com.example.ui.viewmodel.VoiceComparisonState,
    pendingSyncCount: Int,
    isOnline: Boolean
) {
    // Tabs are Navigation Compose destinations: system Back returns to Mapa, each tab keeps
    // its own saved state, and hablaya://tab/<route> deep links open a tab directly.
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentTab = TopDestination.entries.firstOrNull { dest ->
        backStackEntry?.destination?.hierarchy?.any { it.route == dest.route } == true
    } ?: TopDestination.HOME
    val currentVoice = LessonCatalog.findVoiceProfile(preferences.selectedVoiceId)

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavRail = maxWidth >= 700.dp

        if (useNavRail) {
            Row(modifier = Modifier.fillMaxSize()) {
                NavigationRail(
                    modifier = Modifier.statusBarsPadding()
                ) {
                    TopDestination.entries.forEach { dest ->
                        val selected = currentTab == dest
                        NavigationRailItem(
                            selected = selected,
                            onClick = {
                                if (dest == TopDestination.VOICES && currentTab != TopDestination.VOICES) {
                                    voiceViewModel.resetVoiceComparison()
                                }
                                navController.navigateToTab(dest)
                            },
                            icon = {
                                Icon(
                                    imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                    contentDescription = dest.labelEs
                                )
                            },
                            label = { Text(dest.labelEs) },
                            modifier = Modifier.testTag("nav_${dest.route}")
                        )
                    }
                }

                TabContentHost(
                    navController = navController,
                    viewModel = viewModel,
                    blitzViewModel = blitzViewModel,
                    voiceViewModel = voiceViewModel,
                    reviewViewModel = reviewViewModel,
                    allLessons = allLessons,
                    isSyncing = isSyncing,
                    preferences = preferences,
                    progressMap = progressMap,
                    selectedLevel = selectedLevel,
                    currentVoice = currentVoice,
                    speechState = speechState,
                    voiceComparisonState = voiceComparisonState,
                    pendingSyncCount = pendingSyncCount,
                    isOnline = isOnline,
                    onNavigateToVoices = {
                        voiceViewModel.resetVoiceComparison()
                        navController.navigateToTab(TopDestination.VOICES)
                    },
                    modifier = Modifier
                        .weight(1f)
                        .statusBarsPadding()
                )
            }
        } else {
            Scaffold(
                containerColor = MaterialTheme.colorScheme.background,
                contentWindowInsets = WindowInsets(0, 0, 0, 0),
                bottomBar = {
                    NavigationBar {
                        TopDestination.entries.forEach { dest ->
                            val selected = currentTab == dest
                            NavigationBarItem(
                                selected = selected,
                                onClick = {
                                    if (dest == TopDestination.VOICES && currentTab != TopDestination.VOICES) {
                                        voiceViewModel.resetVoiceComparison()
                                    }
                                    navController.navigateToTab(dest)
                                },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = dest.labelEs
                                    )
                                },
                                label = { Text(dest.labelEs) },
                                modifier = Modifier.testTag("nav_${dest.route}")
                            )
                        }
                    }
                }
            ) { innerPadding ->
                TabContentHost(
                    navController = navController,
                    viewModel = viewModel,
                    blitzViewModel = blitzViewModel,
                    voiceViewModel = voiceViewModel,
                    reviewViewModel = reviewViewModel,
                    allLessons = allLessons,
                    isSyncing = isSyncing,
                    preferences = preferences,
                    progressMap = progressMap,
                    selectedLevel = selectedLevel,
                    currentVoice = currentVoice,
                    speechState = speechState,
                    voiceComparisonState = voiceComparisonState,
                    pendingSyncCount = pendingSyncCount,
                    isOnline = isOnline,
                    onNavigateToVoices = {
                        voiceViewModel.resetVoiceComparison()
                        navController.navigateToTab(TopDestination.VOICES)
                    },
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .statusBarsPadding()
                )
            }
        }
    }
}

@Composable
private fun TabContentHost(
    navController: NavHostController,
    viewModel: HablaYaViewModel,
    blitzViewModel: BlitzViewModel,
    voiceViewModel: VoiceComparisonViewModel,
    reviewViewModel: ReviewViewModel,
    allLessons: List<com.example.model.Lesson>,
    isSyncing: Boolean,
    preferences: com.example.data.local.UserPreferences,
    progressMap: Map<String, com.example.model.LessonProgressSummary>,
    selectedLevel: com.example.model.CefrLevel,
    currentVoice: com.example.model.VoiceProfile,
    speechState: com.example.speech.SpeechPlaybackState,
    voiceComparisonState: com.example.ui.viewmodel.VoiceComparisonState,
    pendingSyncCount: Int,
    isOnline: Boolean,
    onNavigateToVoices: () -> Unit,
    modifier: Modifier = Modifier
) {
    val reducedMotion = rememberReducedMotion()
    val celebrateLessonId by viewModel.pendingPathCelebration.collectAsStateWithLifecycle()
    val reviewQueue by reviewViewModel.dailyQueue.collectAsStateWithLifecycle()
    val mistakes by reviewViewModel.mistakes.collectAsStateWithLifecycle()
    Column(modifier = modifier) {
    OfflineBanner(visible = !isOnline, pendingSyncCount = pendingSyncCount)
    val tabModifier = Modifier.fillMaxSize()
    NavHost(
        navController = navController,
        startDestination = TopDestination.HOME.route,
        modifier = Modifier.weight(1f),
        enterTransition = {
            if (reducedMotion) fadeIn(tween(90))
            else slideInHorizontally(tween(260)) { it / 8 } + fadeIn(tween(220))
        },
        exitTransition = { fadeOut(tween(if (reducedMotion) 90 else 140)) },
        popEnterTransition = {
            if (reducedMotion) fadeIn(tween(90))
            else slideInHorizontally(tween(260)) { -it / 8 } + fadeIn(tween(220))
        },
        popExitTransition = { fadeOut(tween(if (reducedMotion) 90 else 140)) }
    ) {
        composable(TopDestination.HOME.route, deepLinks = TopDestination.HOME.deepLinks()) {
        HomeScreen(
            lessons = allLessons,
            isSyncing = isSyncing,
            selectedLevel = selectedLevel,
            progressMap = progressMap,
            preferences = preferences,
            currentVoice = currentVoice,
            isOnline = isOnline,
            onSelectLevel = { viewModel.selectLevel(it) },
            onOpenLesson = { id, mode, resume -> viewModel.startSession(id, mode, resume) },
            onStartBlitz = { blitzViewModel.startBlitzGame() },
            onPlayPocketPhrase = { viewModel.playPocketPhrase(it) },
            onOpenVoiceComparison = onNavigateToVoices,
            modifier = tabModifier,
            celebrateLessonId = celebrateLessonId,
            onCelebrationShown = { viewModel.consumePathCelebration() },
            reviewItems = reviewQueue,
            mistakes = mistakes,
            onStartReview = { reviewViewModel.start(onlyMistakes = false) },
            onPracticeMistakes = { reviewViewModel.start(onlyMistakes = true) },
            onDeleteMistake = { reviewViewModel.deleteMistake(it) }
        )
        }

        composable(TopDestination.PROGRESS.route, deepLinks = TopDestination.PROGRESS.deepLinks()) {
            val progressViewModel: ProgressViewModel = hiltViewModel()
            val progressState by progressViewModel.state.collectAsStateWithLifecycle()
            ProgressScreen(state = progressState, modifier = tabModifier)
        }

        composable(TopDestination.VOICES.route, deepLinks = TopDestination.VOICES.deepLinks()) {
        VoiceComparisonScreen(
            comparisonState = voiceComparisonState,
            speechState = speechState,
            activeDefaultVoiceId = preferences.selectedVoiceId,
            onPlaySample = { voiceViewModel.playBlindVoiceSample(it) },
            onStopAudio = { viewModel.stopAudio() },
            onChooseFavorite = { voiceViewModel.chooseFavoriteVoice(it) },
            onReshuffle = { voiceViewModel.resetVoiceComparison() },
            modifier = tabModifier
        )
        }

        composable(TopDestination.SETTINGS.route, deepLinks = TopDestination.SETTINGS.deepLinks()) {
        SettingsScreen(
            preferences = preferences,
            currentVoice = currentVoice,
            pendingSyncCount = pendingSyncCount,
            onSelectThemeMode = { viewModel.setThemeMode(it) },
            onToggleBiometric = { viewModel.setBiometricLockEnabled(it) },
            onToggleReminders = { viewModel.setRemindersEnabled(it) },
            onTestNotification = { viewModel.sendTestReminderNotification() },
            onOpenVoiceComparison = onNavigateToVoices,
            onClearProgress = { viewModel.clearAllProgress() },
            modifier = tabModifier
        )
        }
    }
    }
}

/** Deep link that opens this tab, e.g. hablaya://tab/voices. */
private fun TopDestination.deepLinks() = listOf(navDeepLink { uriPattern = "hablaya://tab/$route" })

/** Standard bottom-navigation behavior: single copy per tab, state saved and restored. */
private fun NavHostController.navigateToTab(dest: TopDestination) {
    navigate(dest.route) {
        popUpTo(graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}
