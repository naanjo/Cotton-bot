package com.example

import android.Manifest
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.credentials.CredentialManager
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.calendar.CalendarRepository
import com.example.data.settings.SettingsRepository
import com.example.data.weather.WeatherRepository
import com.example.state.AssistantViewModel
import com.example.state.NeededPermissionType
import com.example.ui.auth.AuthScreen
import com.example.ui.auth.signOut
import com.example.ui.common.PortraitRotateOverlay
import com.example.ui.common.rememberDisplayCutoutInfo
import com.example.ui.eyes.AssistantMainScreen
import com.example.ui.onboarding.OnboardingScreen
import com.example.ui.settings.SettingsScreen
import com.example.ui.theme.EyeAssistantTheme
import com.example.ui.theme.TrueBlack
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        configureAppCheck(this, intent)

        enableEdgeToEdge()
        configureFullscreenAndWakeLock()

        setContent {
            AppRoot()
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            hideSystemBars()
        }
    }

    private fun configureFullscreenAndWakeLock() {
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val lp = window.attributes
            lp.layoutInDisplayCutoutMode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            } else {
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
            window.attributes = lp
        }
        hideSystemBars()
    }

    private fun hideSystemBars() {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        val controller = WindowInsetsControllerCompat(window, window.decorView)
        controller.hide(WindowInsetsCompat.Type.systemBars())
        controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
    }
}

private fun FirebaseAuth.authStateFlow(): Flow<FirebaseUser?> = callbackFlow {
    val listener = FirebaseAuth.AuthStateListener { auth ->
        trySend(auth.currentUser)
    }
    addAuthStateListener(listener)
    awaitClose { removeAuthStateListener(listener) }
}

@Composable
private fun AppRoot() {
    val auth = Firebase.auth
    val currentUser by auth.authStateFlow().collectAsStateWithLifecycle(initialValue = auth.currentUser)
    var refreshAuthCounter by remember { mutableStateOf(0) }
    var sampleTestMode by remember { mutableStateOf(false) }

    EyeAssistantTheme {
        if (currentUser == null && !sampleTestMode) {
            AuthScreen(
                onAuthSuccess = { refreshAuthCounter++ },
                onEnterSampleTestMode = { sampleTestMode = true }
            )
        } else {
            val uid = currentUser?.uid ?: "sample_test_user"
            val isSampleOnly = currentUser == null && sampleTestMode
            key(uid, refreshAuthCounter, isSampleOnly) {
                AuthenticatedApp(
                    currentUserId = uid,
                    isSampleTestMode = isSampleOnly,
                    onExitSampleTestMode = { sampleTestMode = false }
                )
            }
        }
    }
}

@Composable
private fun AuthenticatedApp(
    currentUserId: String,
    isSampleTestMode: Boolean,
    onExitSampleTestMode: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val weatherRepo = remember(context) { WeatherRepository(context.applicationContext) }
    val calendarRepo = remember(context) { CalendarRepository(context.applicationContext) }

    val viewModel: AssistantViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY])
                AssistantViewModel(
                    appContext = app,
                    settingsRepository = SettingsRepository(app),
                    weatherRepository = weatherRepo,
                    calendarRepository = calendarRepo
                )
            }
        }
    )

    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val cutoutInfo = rememberDisplayCutoutInfo()
    val lifecycleOwner = LocalLifecycleOwner.current

    DisposableEffect(lifecycleOwner, viewModel) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> viewModel.setAppForeground(true)
                Lifecycle.Event.ON_STOP -> viewModel.setAppForeground(false)
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val singlePermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        if (results[Manifest.permission.READ_CALENDAR] == true) {
            viewModel.refreshCalendarsIfPermitted()
        }
        viewModel.clearPermissionPrompt()
    }

    LaunchedEffect(uiState.missingPermission) {
        when (uiState.missingPermission) {
            NeededPermissionType.MICROPHONE -> {
                singlePermissionLauncher.launch(arrayOf(Manifest.permission.RECORD_AUDIO))
            }
            NeededPermissionType.LOCATION -> {
                singlePermissionLauncher.launch(arrayOf(Manifest.permission.ACCESS_COARSE_LOCATION))
            }
            NeededPermissionType.CALENDAR -> {
                singlePermissionLauncher.launch(
                    arrayOf(
                        Manifest.permission.READ_CALENDAR,
                        Manifest.permission.WRITE_CALENDAR
                    )
                )
            }
            null -> Unit
        }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(TrueBlack)
    ) {
        val isPortrait = maxHeight > maxWidth

        val contentModifier = if (isPortrait) {
            Modifier
                .fillMaxSize()
                .blur(18.dp)
        } else {
            Modifier.fillMaxSize()
        }

        Box(modifier = contentModifier) {
            if (!uiState.settingsLoaded) {
                Box(modifier = Modifier.fillMaxSize().background(TrueBlack))
            } else if (!uiState.settings.onboardingCompleted) {
                OnboardingScreen(
                    initialSettings = uiState.settings,
                    onComplete = { updated ->
                        viewModel.updateSettings { updated }
                    }
                )
            } else {
                val pagerState = rememberPagerState(initialPage = 0, pageCount = { 2 })

                BackHandler(enabled = pagerState.currentPage == 1) {
                    scope.launch { pagerState.animateScrollToPage(0) }
                }

                HorizontalPager(
                    state = pagerState,
                    beyondViewportPageCount = 1,
                    modifier = Modifier.fillMaxSize()
                ) { page ->
                    when (page) {
                        0 -> AssistantMainScreen(
                            uiState = uiState,
                            cutoutInfo = cutoutInfo,
                            isSampleTestMode = isSampleTestMode,
                            sampleDialogues = viewModel.sampleDialogues,
                            shouldPlayBlueGlow = { viewModel.shouldPlayGlowFor(it) },
                            onTriggerSample = { viewModel.runSampleDialogue(it) },
                            onTapStage = { viewModel.onScreenTappedToWake() },
                            onConfirmTimerReplace = { viewModel.confirmTimerReplace() },
                            onCancelTimerReplace = { viewModel.cancelTimerReplace() },
                            onDismissFinishedTimer = { viewModel.dismissFinishedTimer() },
                            onRestartFinishedTimer = { viewModel.restartFinishedTimer() },
                            onConfirmCalendar = { viewModel.confirmCalendarEvent() },
                            onCancelCalendar = { viewModel.cancelCalendarEvent() }
                        )
                        1 -> SettingsScreen(
                            settings = uiState.settings,
                            availableCalendars = uiState.availableCalendars,
                            wakeStandbyNote = uiState.wakeStandbyNote,
                            isSampleTestMode = isSampleTestMode,
                            sampleDialogues = viewModel.sampleDialogues,
                            cutoutInfo = cutoutInfo,
                            weatherRepository = weatherRepo,
                            onUpdateSettings = { viewModel.updateSettings(it) },
                            onRefreshCalendars = { viewModel.refreshCalendarsIfPermitted() },
                            onPermissionsUpdated = { viewModel.onPermissionsUpdated() },
                            onPreviewHumming = { viewModel.previewHummingSound() },
                            onTriggerSample = {
                                scope.launch { pagerState.animateScrollToPage(0) }
                                viewModel.runSampleDialogue(it)
                            },
                            onBackToEyes = {
                                scope.launch { pagerState.animateScrollToPage(0) }
                            },
                            onSignOut = {
                                if (isSampleTestMode) {
                                    onExitSampleTestMode()
                                } else {
                                    signOut(credentialManager, scope)
                                }
                            }
                        )
                    }
                }
            }
        }

        if (isPortrait) {
            PortraitRotateOverlay()
        }
    }
}
