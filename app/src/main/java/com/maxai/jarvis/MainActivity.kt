package com.maxai.jarvis

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import com.google.accompanist.permissions.ExperimentalPermissionsApi
import com.google.accompanist.permissions.isGranted
import com.google.accompanist.permissions.rememberMultiplePermissionsState
import com.maxai.jarvis.core.security.RaspManager
import com.maxai.jarvis.data.remote.AppReleaseInfo
import com.maxai.jarvis.data.remote.AppUpdateRepository
import com.maxai.jarvis.data.remote.UpdateCheckResult
import com.maxai.jarvis.data.repository.AuthRepository
import com.maxai.jarvis.data.repository.AuthResult
import com.maxai.jarvis.data.security.GeminiKeyManager
import com.maxai.jarvis.navigation.Route
import com.maxai.jarvis.service.MaxWakeWordService
import com.maxai.jarvis.ui.components.AppUpdateDialog
import com.maxai.jarvis.ui.AdaptiveSettingsScreen
import com.maxai.jarvis.ui.ChatScreen
import com.maxai.jarvis.ui.CommandsLibraryScreen
import com.maxai.jarvis.ui.DisclosureScreen
import com.maxai.jarvis.ui.EvalDashboardScreen
import com.maxai.jarvis.ui.GeminiSetupScreen
import com.maxai.jarvis.ui.HelpScreen
import com.maxai.jarvis.ui.KnowledgeBaseScreen
import com.maxai.jarvis.ui.LoginScreen
import com.maxai.jarvis.ui.PersonalDetailsScreen
import com.maxai.jarvis.ui.PrivacyPolicyScreen
import com.maxai.jarvis.ui.ProfileScreen
import com.maxai.jarvis.ui.ReportIssueScreen
import com.maxai.jarvis.ui.SignupScreen
import com.maxai.jarvis.ui.SplashScreen
import com.maxai.jarvis.ui.SuggestionScreen
import com.maxai.jarvis.ui.TermsOfServiceScreen
import com.maxai.jarvis.ui.theme.MAXAITheme
import com.maxai.jarvis.ui.theme.MaxRadii
import com.maxai.jarvis.ui.theme.MaxTheme
import com.maxai.jarvis.ui.theme.MaxThemeMode
import com.maxai.jarvis.ui.theme.MotionSpecs
import com.maxai.jarvis.util.PreferenceManager
import com.maxai.jarvis.util.ScreenRecordingService
import com.maxai.jarvis.util.ServiceUtils
import com.maxai.jarvis.util.SystemPromptRegistry
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import timber.log.Timber
import java.security.MessageDigest
import java.security.SecureRandom
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : FragmentActivity() {

    companion object {
        const val ACTION_OPEN_CHAT = "com.maxai.jarvis.ACTION_OPEN_CHAT"
        const val ACTION_START_SCREEN_RECORDING = "com.maxai.jarvis.START_SCREEN_RECORDING"
        internal const val EXTRA_SCREEN_RECORDING_TOKEN = "com.maxai.jarvis.extra.SCREEN_RECORDING_TOKEN"

        private val screenRecordingToken: String by lazy {
            val bytes = ByteArray(32)
            SecureRandom().nextBytes(bytes)
            bytes.joinToString("") { "%02x".format(it) }
        }

        internal fun createScreenRecordingIntent(context: Context): Intent =
            Intent(context, MainActivity::class.java).apply {
                action = ACTION_START_SCREEN_RECORDING
                setPackage(context.packageName)
                putExtra(EXTRA_SCREEN_RECORDING_TOKEN, screenRecordingToken)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            }

        internal fun isAuthorizedScreenRecordingIntent(
            intent: Intent?,
            expectedToken: String = screenRecordingToken
        ): Boolean {
            if (intent?.action != ACTION_START_SCREEN_RECORDING) return false
            val provided = intent.getStringExtra(EXTRA_SCREEN_RECORDING_TOKEN) ?: return false
            if (provided.isEmpty() || expectedToken.isEmpty()) return false
            return MessageDigest.isEqual(
                provided.toByteArray(Charsets.UTF_8),
                expectedToken.toByteArray(Charsets.UTF_8)
            )
        }
    }

    @Inject lateinit var preferenceManager: PreferenceManager
    @Inject lateinit var authRepository: AuthRepository
    @Inject lateinit var geminiKeyManager: GeminiKeyManager
    @Inject lateinit var promptRegistry: SystemPromptRegistry
    @Inject lateinit var appUpdateRepository: AppUpdateRepository
    @Inject lateinit var distributionPolicy: com.maxai.jarvis.di.DistributionPolicy

    private var openChatSignal by mutableIntStateOf(0)

    @Volatile
    private var keepSystemSplash: Boolean = true

    private val screenCaptureLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == RESULT_OK && result.data != null) {
            val serviceIntent = Intent(this, ScreenRecordingService::class.java).apply {
                putExtra(ScreenRecordingService.EXTRA_RESULT_CODE, result.resultCode)
                putExtra(ScreenRecordingService.EXTRA_DATA, result.data)
            }
            runCatching { startForegroundService(serviceIntent) }
                .onFailure { Timber.e(it, "Failed to start ScreenRecordingService") }
            moveTaskToBack(true)
        } else {
            Timber.e("Screen capture permission denied")
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        val splashScreen = installSplashScreen()
        super.onCreate(savedInstanceState)
        splashScreen.setKeepOnScreenCondition { keepSystemSplash }

        // Display Refresh Rate Optimization matching active physical resolution
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val activeMode = display?.mode
            val bestMode = if (activeMode != null) {
                display?.supportedModes
                    ?.filter { it.physicalWidth == activeMode.physicalWidth && it.physicalHeight == activeMode.physicalHeight }
                    ?.maxByOrNull { it.refreshRate }
            } else {
                display?.supportedModes?.maxByOrNull { it.refreshRate }
            }
            val params = window.attributes
            if (bestMode != null && bestMode.refreshRate > 60f) {
                params.preferredDisplayModeId = bestMode.modeId
            } else {
                params.preferredDisplayModeId = 0
            }
            window.attributes = params
        }

        val openedForChat = savedInstanceState == null && intent?.action == ACTION_OPEN_CHAT
        if (savedInstanceState == null && isAuthorizedScreenRecordingIntent(intent)) {
            setIntent(Intent(intent).apply {
                action = null
                removeExtra(EXTRA_SCREEN_RECORDING_TOKEN)
            })
            requestScreenCapture()
        } else if (intent?.action == ACTION_START_SCREEN_RECORDING) {
            Timber.w("Rejected unauthenticated START_SCREEN_RECORDING intent")
            setIntent(Intent(intent).apply {
                action = null
                removeExtra(EXTRA_SCREEN_RECORDING_TOKEN)
            })
        } else if (openedForChat) {
            openChatSignal++
            setIntent(Intent(intent).apply { action = null })
        }

        enableEdgeToEdge()

        setContent {
            var showSplash by rememberSaveable { mutableStateOf(!openedForChat) }
            LaunchedEffect(openChatSignal) {
                if (openChatSignal > 0) {
                    showSplash = false
                }
            }

            val launchStateFlow = remember(preferenceManager) {
                combine(
                    preferenceManager.isDisclosureAgreed,
                    preferenceManager.isLoggedIn,
                    preferenceManager.userEmail
                ) { agreed, loggedIn, email ->
                    Triple(agreed, loggedIn, email)
                }
            }
            val launchState by launchStateFlow.collectAsStateWithLifecycle(initialValue = null)
            val savedEmail = launchState?.third
            val useDynamicColor by preferenceManager.isDynamicColorEnabled.collectAsStateWithLifecycle(initialValue = false)
            val rawThemeMode by preferenceManager.themeMode.collectAsStateWithLifecycle(initialValue = MaxThemeMode.SYSTEM.storageValue)
            val coroutineScope = rememberCoroutineScope()

            SideEffect {
                keepSystemSplash = launchState == null
            }

            // Environment-Aware Security Check off the main thread
            val isEnvSecure by produceState(initialValue = true) {
                value = withContext(Dispatchers.IO) {
                    RaspManager(this@MainActivity).isEnvironmentSecure()
                }
            }
            var securityAcknowledged by rememberSaveable { mutableStateOf(false) }
            var showSecurityWarning by rememberSaveable { mutableStateOf(false) }
            LaunchedEffect(isEnvSecure, securityAcknowledged) {
                if (!isEnvSecure && !securityAcknowledged) {
                    showSecurityWarning = true
                }
            }

            val currentLaunchState = launchState
            val appState = when {
                currentLaunchState == null -> "Loading"
                !currentLaunchState.first -> "Disclosure"
                !currentLaunchState.second -> "Auth"
                else -> "Main"
            }

            MAXAITheme(
                themeMode = MaxThemeMode.fromStorage(rawThemeMode),
                dynamicColor = useDynamicColor
            ) {
                val colors = MaxTheme.colors
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = colors.background
                ) {
                    if (showSecurityWarning && !showSplash && appState != "Loading") {
                        AlertDialog(
                            onDismissRequest = {},
                            properties = DialogProperties(
                                dismissOnBackPress = false,
                                dismissOnClickOutside = false
                            ),
                            containerColor = colors.surfaceElevated,
                            titleContentColor = colors.dangerText,
                            textContentColor = colors.textSecondary,
                            shape = RoundedCornerShape(MaxRadii.card),
                            title = {
                                Text(
                                    text = "Security Alert",
                                    style = MaterialTheme.typography.titleLarge
                                )
                            },
                            text = {
                                Text(
                                    text = "MAX AI detected an elevated risk environment (Root, Emulator, or Hooking framework). Sensitive local automation should be used with caution.",
                                    style = MaterialTheme.typography.bodyMedium
                                )
                            },
                            confirmButton = {
                                TextButton(onClick = {
                                    securityAcknowledged = true
                                    showSecurityWarning = false
                                }) {
                                    Text("I Understand", color = colors.accentText)
                                }
                            },
                            dismissButton = {
                                TextButton(onClick = { finish() }) {
                                    Text("Exit", color = colors.dangerText)
                                }
                            }
                        )
                    }

                    if (showSplash) {
                        SplashScreen(onAnimationFinished = { showSplash = false })
                    } else {
                        when (appState) {
                            "Disclosure" -> {
                                DisclosureScreen(
                                    onAgree = {
                                        coroutineScope.launch {
                                            preferenceManager.setDisclosureAgreed(true)
                                        }
                                    },
                                    onExit = { finish() }
                                )
                            }
                            "Auth" -> {
                                AuthNavigation(
                                    authRepository = authRepository,
                                    savedEmail = savedEmail
                                )
                            }
                            "Main" -> {
                                MainContent(
                                    geminiKeyManager = geminiKeyManager,
                                    preferenceManager = preferenceManager,
                                    promptRegistry = promptRegistry,
                                    appUpdateRepository = appUpdateRepository,
                                    distributionPolicy = distributionPolicy,
                                    openChatSignal = openChatSignal
                                )
                            }
                            else -> {
                                // Keep system splash condition active until DataStore emits non-null values.
                            }
                        }
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (isAuthorizedScreenRecordingIntent(intent)) {
            setIntent(Intent(intent).apply {
                action = null
                removeExtra(EXTRA_SCREEN_RECORDING_TOKEN)
            })
            requestScreenCapture()
        } else if (intent.action == ACTION_START_SCREEN_RECORDING) {
            Timber.w("Rejected unauthenticated START_SCREEN_RECORDING intent")
            setIntent(Intent(intent).apply {
                action = null
                removeExtra(EXTRA_SCREEN_RECORDING_TOKEN)
            })
        } else if (intent.action == ACTION_OPEN_CHAT) {
            openChatSignal++
            setIntent(Intent(intent).apply { action = null })
        } else {
            setIntent(intent)
        }
    }

    private fun requestScreenCapture() {
        runCatching {
            val mpManager = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
            screenCaptureLauncher.launch(mpManager.createScreenCaptureIntent())
        }.onFailure {
            Timber.e(it, "Failed to request screen capture")
        }
    }
}

@Composable
fun AuthNavigation(
    authRepository: AuthRepository,
    savedEmail: String?
) {
    val backStack = rememberNavBackStack(if (savedEmail.isNullOrBlank()) Route.Signup else Route.Login)
    val coroutineScope = rememberCoroutineScope()
    var authError by remember { mutableStateOf<String?>(null) }
    var isLoading by remember { mutableStateOf(false) }
    val reducedMotion = MaxTheme.reducedMotion

    fun replaceTop(target: Route) {
        authError = null
        if (backStack.lastOrNull() != target) {
            if (backStack.isNotEmpty()) {
                backStack[backStack.lastIndex] = target
            } else {
                backStack.add(target)
            }
        }
    }

    NavDisplay(
        backStack = backStack,
        onBack = { if (backStack.size > 1) backStack.removeAt(backStack.lastIndex) },
        entryDecorators = listOf(
            rememberSaveableStateHolderNavEntryDecorator(),
            rememberViewModelStoreNavEntryDecorator()
        ),
        transitionSpec = {
            if (reducedMotion) {
                fadeIn(animationSpec = tween(0)) togetherWith fadeOut(animationSpec = tween(0))
            } else {
                slideInHorizontally(
                    animationSpec = MotionSpecs.iosPushSpring(reducedMotion),
                    initialOffsetX = { fullWidth -> fullWidth }
                ) + fadeIn(animationSpec = MotionSpecs.standardTween(MotionSpecs.TransitionDurationMs, reducedMotion)) togetherWith
                    slideOutHorizontally(
                        animationSpec = MotionSpecs.iosPushSpring(reducedMotion),
                        targetOffsetX = { fullWidth -> -(fullWidth * 0.24f).toInt() }
                    ) + fadeOut(animationSpec = MotionSpecs.standardTween(MotionSpecs.TransitionDurationMs, reducedMotion))
            }
        },
        popTransitionSpec = {
            if (reducedMotion) {
                fadeIn(animationSpec = tween(0)) togetherWith fadeOut(animationSpec = tween(0))
            } else {
                slideInHorizontally(
                    animationSpec = MotionSpecs.iosPushSpring(reducedMotion),
                    initialOffsetX = { fullWidth -> -(fullWidth * 0.24f).toInt() }
                ) + fadeIn(animationSpec = MotionSpecs.standardTween(MotionSpecs.TransitionDurationMs, reducedMotion)) togetherWith
                    slideOutHorizontally(
                        animationSpec = MotionSpecs.iosPushSpring(reducedMotion),
                        targetOffsetX = { fullWidth -> fullWidth }
                    ) + fadeOut(animationSpec = MotionSpecs.standardTween(MotionSpecs.TransitionDurationMs, reducedMotion))
            }
        }
    ) { route ->
        NavEntry(key = route) {
            when (route) {
                is Route.Login -> {
                    LoginScreen(
                        isLoading = isLoading,
                        errorMessage = authError,
                        initialEmail = savedEmail.orEmpty(),
                        onLoginSuccess = { email, pass ->
                            coroutineScope.launch {
                                authError = null
                                isLoading = true
                                val result = if (email == "BIOMETRIC_AUTH") {
                                    authRepository.biometricLogin()
                                } else {
                                    authRepository.login(email, pass)
                                }
                                if (result is AuthResult.Error) {
                                    authError = result.message
                                }
                                isLoading = false
                            }
                        },
                        onNavigateToSignup = { replaceTop(Route.Signup) }
                    )
                }
                is Route.Signup -> {
                    SignupScreen(
                        isLoading = isLoading,
                        errorMessage = authError,
                        onSignupSuccess = { name, email, pass ->
                            coroutineScope.launch {
                                authError = null
                                isLoading = true
                                val result = authRepository.signup(name, email, pass)
                                if (result is AuthResult.Error) {
                                    authError = result.message
                                }
                                isLoading = false
                            }
                        },
                        onNavigateToLogin = { replaceTop(Route.Login) }
                    )
                }
            }
        }
    }
}

@android.annotation.SuppressLint("InlinedApi")
internal fun buildRuntimePermissions(
    sdkInt: Int,
    supportsDirectTelephony: Boolean
): List<String> = buildList {
    add(Manifest.permission.RECORD_AUDIO)
    add(Manifest.permission.CAMERA)
    add(Manifest.permission.READ_CONTACTS)
    if (supportsDirectTelephony) {
        add(Manifest.permission.SEND_SMS)
        add(Manifest.permission.CALL_PHONE)
        add(Manifest.permission.READ_PHONE_STATE)
        add(Manifest.permission.ANSWER_PHONE_CALLS)
    }
    add(Manifest.permission.SET_ALARM)
    add(Manifest.permission.WRITE_CALENDAR)
    if (sdkInt >= Build.VERSION_CODES.S) {
        add(Manifest.permission.BLUETOOTH_CONNECT)
    }
    if (sdkInt >= Build.VERSION_CODES.TIRAMISU) {
        add(Manifest.permission.POST_NOTIFICATIONS)
    }
}

@OptIn(ExperimentalPermissionsApi::class)
@Composable
fun MainContent(
    geminiKeyManager: GeminiKeyManager,
    preferenceManager: PreferenceManager,
    promptRegistry: SystemPromptRegistry,
    appUpdateRepository: AppUpdateRepository? = null,
    distributionPolicy: com.maxai.jarvis.di.DistributionPolicy = com.maxai.jarvis.di.DefaultDirectDistributionPolicy,
    openChatSignal: Int = 0
) {
    val permissionsToRequest = remember(distributionPolicy.supportsDirectTelephony) {
        buildRuntimePermissions(
            sdkInt = Build.VERSION.SDK_INT,
            supportsDirectTelephony = distributionPolicy.supportsDirectTelephony
        )
    }

    val permissionsState = rememberMultiplePermissionsState(permissionsToRequest)
    val hapticFeedback = LocalHapticFeedback.current
    val context = LocalContext.current
    val updateScope = rememberCoroutineScope()
    val wakeWordEnabled by preferenceManager.isWakeWordEnabled.collectAsStateWithLifecycle(initialValue = false)
    var requestedPermissionsOnce by rememberSaveable { mutableStateOf(false) }
    var availableUpdate by remember { mutableStateOf<AppReleaseInfo?>(null) }
    var updatePromptDismissed by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(appUpdateRepository, distributionPolicy.canSelfUpdate) {
        if (distributionPolicy.canSelfUpdate && appUpdateRepository != null && !updatePromptDismissed && availableUpdate == null) {
            val result = appUpdateRepository.checkForUpdates(forceManual = false)
            if (result is UpdateCheckResult.Available) {
                availableUpdate = result.release
            }
        }
    }
    val micPermissionGranted = permissionsState.permissions
        .firstOrNull { it.permission == Manifest.permission.RECORD_AUDIO }
        ?.status?.isGranted == true

    LaunchedEffect(micPermissionGranted, permissionsState.allPermissionsGranted, wakeWordEnabled) {
        if (!permissionsState.allPermissionsGranted && !requestedPermissionsOnce) {
            requestedPermissionsOnce = true
            permissionsState.launchMultiplePermissionRequest()
        }
        val micGranted = micPermissionGranted || ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (wakeWordEnabled && micGranted && !MaxWakeWordService.isRunning.value) {
            runCatching {
                context.startForegroundService(Intent(context, MaxWakeWordService::class.java))
            }.onFailure { Timber.w(it, "Failed to auto-start MaxWakeWordService") }
        }
    }

    val backStack = rememberNavBackStack(Route.Settings)
    val reducedMotion = MaxTheme.reducedMotion
    var pendingChatDraft by rememberSaveable { mutableStateOf<String?>(null) }

    fun navigateSingleTop(target: Route) {
        if (backStack.lastOrNull() != target) {
            backStack.add(target)
        }
    }

    fun popBack() {
        if (backStack.size > 1) {
            backStack.removeAt(backStack.lastIndex)
        }
    }

    fun bringChatToFront() {
        val existingChatIndex = backStack.indexOfLast { it == Route.Chat }
        if (existingChatIndex >= 0) {
            while (backStack.lastIndex > existingChatIndex) {
                backStack.removeAt(backStack.lastIndex)
            }
        } else {
            backStack.add(Route.Chat)
        }
    }

    LaunchedEffect(openChatSignal) {
        if (openChatSignal > 0) {
            bringChatToFront()
        }
    }

    var showTeachingDialog by rememberSaveable { mutableStateOf(false) }
    var teachingRequiresAccessibility by rememberSaveable { mutableStateOf(false) }

    fun launchTeachingFlow() {
        hapticFeedback.performHapticFeedback(HapticFeedbackType.LongPress)
        teachingRequiresAccessibility = !ServiceUtils.isAccessibilityServiceEnabled(context)
        showTeachingDialog = true
    }

    if (showTeachingDialog) {
        AlertDialog(
            onDismissRequest = { showTeachingDialog = false },
            containerColor = MaxTheme.colors.surfaceElevated,
            titleContentColor = MaxTheme.colors.textPrimary,
            textContentColor = MaxTheme.colors.textSecondary,
            shape = RoundedCornerShape(MaxRadii.card),
            title = {
                Text(
                    text = if (teachingRequiresAccessibility) {
                        "Enable Accessibility Service"
                    } else {
                        "Teach Custom Workflow"
                    }
                )
            },
            text = {
                Text(
                    text = if (teachingRequiresAccessibility) {
                        "To record a custom macro by demonstrating taps on screen, first enable the MAX AI Accessibility Service in Android Settings."
                    } else {
                        "MAX AI will display a floating recording bar so you can demonstrate your workflow step-by-step and replay it by voice."
                    },
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    showTeachingDialog = false
                    if (teachingRequiresAccessibility) {
                        runCatching {
                            context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                        }.onFailure { Timber.w(it, "Unable to open Accessibility Settings") }
                    } else {
                        val intent = Intent("com.maxai.jarvis.START_TEACHING").apply {
                            setPackage(context.packageName)
                            addFlags(Intent.FLAG_RECEIVER_FOREGROUND)
                        }
                        context.sendBroadcast(intent, ServiceUtils.INTERNAL_COMMAND_PERMISSION)
                    }
                }) {
                    Text(
                        text = if (teachingRequiresAccessibility) "Open Settings" else "Start Recording",
                        color = MaxTheme.colors.accentText
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showTeachingDialog = false }) {
                    Text("Cancel", color = MaxTheme.colors.textSecondary)
                }
            }
        )
    }

    val currentUpdate = availableUpdate
    if (distributionPolicy.canSelfUpdate && currentUpdate != null && appUpdateRepository != null && !updatePromptDismissed && !showTeachingDialog) {
        AppUpdateDialog(
            release = currentUpdate,
            updateRepository = appUpdateRepository,
            onDismiss = {
                appUpdateRepository.resetDownloadState()
                updatePromptDismissed = true
                availableUpdate = null
            },
            onSkipVersion = { skippedTag ->
                updateScope.launch {
                    appUpdateRepository.skipVersion(skippedTag)
                }
                appUpdateRepository.resetDownloadState()
                updatePromptDismissed = true
                availableUpdate = null
            }
        )
    }

    NavDisplay(
        backStack = backStack,
        onBack = { popBack() },
        entryDecorators = listOf(
            rememberSaveableStateHolderNavEntryDecorator(),
            rememberViewModelStoreNavEntryDecorator()
        ),
        transitionSpec = {
            if (reducedMotion) {
                fadeIn(animationSpec = tween(0)) togetherWith fadeOut(animationSpec = tween(0))
            } else {
                // Apple-style GPU-composited horizontal spring parallax across all device tiers
                slideInHorizontally(
                    animationSpec = MotionSpecs.iosPushSpring(reducedMotion),
                    initialOffsetX = { fullWidth -> fullWidth }
                ) togetherWith
                    slideOutHorizontally(
                        animationSpec = MotionSpecs.iosPushSpring(reducedMotion),
                        targetOffsetX = { fullWidth -> -(fullWidth * 0.24f).toInt() }
                    ) + fadeOut(
                        animationSpec = tween(
                            durationMillis = MotionSpecs.TransitionDurationMs,
                            easing = MotionSpecs.IosDecelerationEasing
                        )
                    )
            }
        },
        popTransitionSpec = {
            if (reducedMotion) {
                fadeIn(animationSpec = tween(0)) togetherWith fadeOut(animationSpec = tween(0))
            } else {
                slideInHorizontally(
                    animationSpec = MotionSpecs.iosPushSpring(reducedMotion),
                    initialOffsetX = { fullWidth -> -(fullWidth * 0.24f).toInt() }
                ) + fadeIn(
                    animationSpec = tween(
                        durationMillis = MotionSpecs.TransitionDurationMs,
                        easing = MotionSpecs.IosDecelerationEasing
                    )
                ) togetherWith
                    slideOutHorizontally(
                        animationSpec = MotionSpecs.iosPushSpring(reducedMotion),
                        targetOffsetX = { fullWidth -> fullWidth }
                    )
            }
        },
        predictivePopTransitionSpec = {
            if (reducedMotion) {
                fadeIn(animationSpec = tween(0)) togetherWith fadeOut(animationSpec = tween(0))
            } else {
                slideInHorizontally(
                    animationSpec = MotionSpecs.iosPushSpring(reducedMotion),
                    initialOffsetX = { fullWidth -> -(fullWidth * 0.24f).toInt() }
                ) + fadeIn(
                    animationSpec = tween(
                        durationMillis = MotionSpecs.TransitionDurationMs,
                        easing = MotionSpecs.IosDecelerationEasing
                    )
                ) togetherWith
                    slideOutHorizontally(
                        animationSpec = MotionSpecs.iosPushSpring(reducedMotion),
                        targetOffsetX = { fullWidth -> fullWidth }
                    )
            }
        }
    ) { route ->
        NavEntry(key = route) {
            when (route) {
                is Route.Chat -> {
                    ChatScreen(
                        onBack = { popBack() },
                        onOpenCommandLibrary = { navigateSingleTop(Route.CommandsLibrary) },
                        onOpenGeminiSetup = { navigateSingleTop(Route.GeminiSetup) },
                        initialDraft = pendingChatDraft,
                        onInitialDraftConsumed = { pendingChatDraft = null }
                    )
                }
                is Route.Settings -> {
                    AdaptiveSettingsScreen(
                        onNavigateToChat = { bringChatToFront() },
                        onNavigateToLibrary = { navigateSingleTop(Route.CommandsLibrary) },
                        onNavigateToGemini = { navigateSingleTop(Route.GeminiSetup) },
                        onNavigateToKnowledgeBase = { navigateSingleTop(Route.KnowledgeBase) },
                        onNavigateToSuggestions = { navigateSingleTop(Route.Suggestions) },
                        onNavigateToProfile = { navigateSingleTop(Route.Profile) },
                        onNavigateToHelp = { navigateSingleTop(Route.Help) },
                        onNavigateToPrivacy = { navigateSingleTop(Route.PrivacyPolicy) },
                        onNavigateToTerms = { navigateSingleTop(Route.TermsOfService) },
                        geminiKeyManager = geminiKeyManager,
                        promptRegistry = promptRegistry,
                        onSelectCommandForChat = { commandPrompt ->
                            pendingChatDraft = commandPrompt
                            bringChatToFront()
                        },
                        onCreateCustomCommand = { launchTeachingFlow() }
                    )
                }
                is Route.KnowledgeBase -> {
                    KnowledgeBaseScreen(onBack = { popBack() })
                }
                is Route.Suggestions -> {
                    SuggestionScreen(onBack = { popBack() })
                }
                is Route.PersonalDetails -> {
                    PersonalDetailsScreen(
                        onBack = { popBack() },
                        preferenceManager = preferenceManager
                    )
                }
                is Route.GeminiSetup -> {
                    GeminiSetupScreen(
                        keyManager = geminiKeyManager,
                        onBack = { popBack() },
                        onNavigateToEval = { navigateSingleTop(Route.EvalDashboard) }
                    )
                }
                is Route.CommandsLibrary -> {
                    CommandsLibraryScreen(
                        onBack = { popBack() },
                        onCommandSelected = { commandPrompt ->
                            pendingChatDraft = commandPrompt
                            bringChatToFront()
                        },
                        onCreateCustomCommand = { launchTeachingFlow() }
                    )
                }
                is Route.Help -> {
                    HelpScreen(
                        onBack = { popBack() },
                        onNavigateToReport = { navigateSingleTop(Route.ReportIssue) }
                    )
                }
                is Route.ReportIssue -> {
                    ReportIssueScreen(
                        onBack = { popBack() },
                        preferenceManager = preferenceManager,
                        keyManager = geminiKeyManager
                    )
                }
                is Route.Profile -> {
                    ProfileScreen(
                        onBack = { popBack() },
                        onNavigateToPersonalDetails = { navigateSingleTop(Route.PersonalDetails) }
                    )
                }
                is Route.EvalDashboard -> {
                    EvalDashboardScreen(
                        promptRegistry = promptRegistry,
                        onBack = { popBack() }
                    )
                }
                is Route.PrivacyPolicy -> {
                    PrivacyPolicyScreen(onBack = { popBack() })
                }
                is Route.TermsOfService -> {
                    TermsOfServiceScreen(onBack = { popBack() })
                }
                is Route.Splash -> {
                    SplashScreen(onAnimationFinished = { popBack() })
                }
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
fun MainActivityPreview() {
    MAXAITheme {
        AdaptiveSettingsScreen(
            onNavigateToLibrary = {},
            onNavigateToGemini = {},
            onNavigateToKnowledgeBase = {},
            onNavigateToSuggestions = {},
            onNavigateToProfile = {},
            onNavigateToHelp = {}
        )
    }
}
