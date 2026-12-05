package com.maxai.jarvis

import android.Manifest
import android.content.Context
import android.content.Intent
import android.media.projection.MediaProjectionManager
import android.os.Bundle
import androidx.fragment.app.FragmentActivity
import timber.log.Timber
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.ui.NavDisplay
import com.google.accompanist.permissions.ExperimentalPermissionsApi
import com.google.accompanist.permissions.rememberMultiplePermissionsState
import com.maxai.jarvis.core.security.RaspManager
import com.maxai.jarvis.data.repository.AuthRepository
import com.maxai.jarvis.data.security.GeminiKeyManager
import com.maxai.jarvis.navigation.Route
import com.maxai.jarvis.ui.*
import com.maxai.jarvis.ui.theme.MAXAITheme
import com.maxai.jarvis.util.OEMManager
import com.maxai.jarvis.util.PreferenceManager
import com.maxai.jarvis.util.ScreenRecordingService
import com.maxai.jarvis.util.SystemPromptRegistry
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : FragmentActivity() {

    companion object {
        const val ACTION_OPEN_CHAT = "com.maxai.jarvis.ACTION_OPEN_CHAT"
    }

    @Inject lateinit var preferenceManager: PreferenceManager
    @Inject lateinit var authRepository: AuthRepository
    @Inject lateinit var geminiKeyManager: GeminiKeyManager
    @Inject lateinit var promptRegistry: SystemPromptRegistry

    private var openChatSignal by mutableIntStateOf(0)

    private val screenCaptureLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == RESULT_OK && result.data != null) {
            val serviceIntent = Intent(this, ScreenRecordingService::class.java).apply {
                putExtra(ScreenRecordingService.EXTRA_RESULT_CODE, result.resultCode)
                putExtra(ScreenRecordingService.EXTRA_DATA, result.data)
            }
            startForegroundService(serviceIntent)
            // Go back to where we were
            moveTaskToBack(true)
        } else {
            Timber.e("Screen capture permission denied")
        }
    }

    @OptIn(ExperimentalPermissionsApi::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        
        // --- ADAPTIVE SECURITY INITIALIZATION ---
        val raspManager = com.maxai.jarvis.core.security.RaspManager(this)
        if (!raspManager.isEnvironmentSecure()) {
            // Environment compromised (Root, Frida, Emulator detected in Release)
            // We could kill the process here if desired, but for now we warn via UI logic.
            Timber.e("SECURITY ALERT: Environment compromised!")
        }

        // Validate App Signature via Native Vault
        // This is just a conceptual hook; in a real app, you'd use the actual native call.
        // val isSignatureValid = com.maxai.jarvis.core.security.SecurityVault.checkSignature("CURRENT_SIG")

        // System Display Optimization
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) {
            val display = this.display
            val supportedModes = display?.supportedModes
            
            // Find the mode with the highest refresh rate for high-end devices (90Hz/120Hz/144Hz)
            val bestMode = supportedModes?.maxByOrNull { it.refreshRate }
            
            val params = window.attributes
            if (bestMode != null && bestMode.refreshRate > 60f) {
                Timber.i("MAX AI: High Refresh Rate Detected (${bestMode.refreshRate}Hz). Optimizing for smoothness.")
                params.preferredDisplayModeId = bestMode.modeId
            } else {
                params.preferredDisplayModeId = 0 // Default system choice
            }
            
            window.attributes = params
            Timber.i("MAX AI: Screen Refresh Rate set. Actual: ${display?.refreshRate}Hz")
        }

        val openedForChat = savedInstanceState == null && intent?.action == ACTION_OPEN_CHAT
        if (intent?.action == "com.maxai.jarvis.START_SCREEN_RECORDING") {
            requestScreenCapture()
        } else if (openedForChat) {
            openChatSignal++
            setIntent(Intent(intent).apply { action = null })
        }

        enableEdgeToEdge()
        
        setContent {
            var showSplash by remember { mutableStateOf(!openedForChat) }
            LaunchedEffect(openChatSignal) {
                if (openChatSignal > 0) {
                    showSplash = false
                }
            }
            val isAgreed by preferenceManager.isDisclosureAgreed.collectAsState(initial = null)
            val isLoggedIn by preferenceManager.isLoggedIn.collectAsState(initial = null)
            val savedEmail by preferenceManager.userEmail.collectAsState(initial = null)
            val useDynamicColor by preferenceManager.isDynamicColorEnabled.collectAsState(initial = false)
            val coroutineScope = rememberCoroutineScope()
            
            // Environment-Aware Security Check (Async off main thread)
            val isEnvSecure by produceState(initialValue = true) {
                value = withContext(Dispatchers.IO) {
                    RaspManager(this@MainActivity).isEnvironmentSecure()
                }
            }
            var showSecurityWarning by remember { mutableStateOf(false) }
            LaunchedEffect(isEnvSecure) {
                if (!isEnvSecure) showSecurityWarning = true
            }
            
            val appState by remember {
                derivedStateOf {
                    if (com.maxai.jarvis.BuildConfig.DEBUG) return@derivedStateOf "Main" // DEVELOPER BYPASS
                    
                    when {
                        isAgreed == null || isLoggedIn == null -> "Loading"
                        isAgreed == false -> "Disclosure"
                        isLoggedIn == false -> "Auth"
                        else -> "Main"
                    }
                }
            }
            
            MAXAITheme(dynamicColor = useDynamicColor) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    if (showSecurityWarning) {
                        androidx.compose.material3.AlertDialog(
                            onDismissRequest = { showSecurityWarning = false },
                            title = { androidx.compose.material3.Text("Security Alert") },
                            text = { androidx.compose.material3.Text("MAX AI has detected that your environment might be compromised (Root, Emulator, or Hooking detected). For enterprise security, sensitive features may be restricted. Do you want to continue?") },
                            confirmButton = {
                                androidx.compose.material3.TextButton(onClick = { showSecurityWarning = false }) {
                                    androidx.compose.material3.Text("I Understand")
                                }
                            },
                            dismissButton = {
                                androidx.compose.material3.TextButton(onClick = { finish() }) {
                                    androidx.compose.material3.Text("Exit")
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
                                    onAgree = { coroutineScope.launch { preferenceManager.setDisclosureAgreed(true) } },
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
                                    openChatSignal = openChatSignal
                                )
                            }
                            else -> {
                                // Keep showing splash or a loader while state is null
                            }
                        }
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.action == "com.maxai.jarvis.START_SCREEN_RECORDING") {
            setIntent(intent)
            requestScreenCapture()
        } else if (intent.action == ACTION_OPEN_CHAT) {
            openChatSignal++
            setIntent(Intent(intent).apply { action = null })
        } else {
            setIntent(intent)
        }
    }

    private fun requestScreenCapture() {
        val mpManager = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        screenCaptureLauncher.launch(mpManager.createScreenCaptureIntent())
    }
}

@Composable
fun AuthNavigation(
    authRepository: AuthRepository,
    savedEmail: String?
) {
    val backStack = rememberNavBackStack(if (savedEmail == null) Route.Signup else Route.Login)
    val coroutineScope = rememberCoroutineScope()
    var authError by remember { mutableStateOf<String?>(null) }
    var isLoading by remember { mutableStateOf(false) }
    val reducedMotion = com.maxai.jarvis.ui.theme.MaxTheme.reducedMotion

    NavDisplay(
        backStack = backStack,
        onBack = { if (backStack.size > 1) backStack.removeAt(backStack.size - 1) },
        transitionSpec = {
            if (reducedMotion) {
                fadeIn(animationSpec = tween(0)) togetherWith fadeOut(animationSpec = tween(0))
            } else {
                fadeIn(animationSpec = tween(240, easing = LinearOutSlowInEasing)) +
                        slideInHorizontally(animationSpec = tween(240, easing = LinearOutSlowInEasing)) { it / 12 } togetherWith
                        fadeOut(animationSpec = tween(180))
            }
        }
    ) { route ->
        NavEntry(key = route) {
            when (route) {
                is Route.Login -> {
                    LoginScreen(
                        isLoading = isLoading,
                        errorMessage = authError,
                        onLoginSuccess = { email, pass ->
                            coroutineScope.launch {
                                authError = null
                                isLoading = true
                                val result = if (email == "BIOMETRIC_AUTH") {
                                    authRepository.biometricLogin()
                                } else {
                                    authRepository.login(email, pass)
                                }
                                when (result) {
                                    is com.maxai.jarvis.data.repository.AuthResult.Success -> {
                                        // preferenceManager state updated in repo
                                    }
                                    is com.maxai.jarvis.data.repository.AuthResult.Error -> {
                                        authError = result.message
                                    }
                                }
                                isLoading = false
                            }
                        },
                        onNavigateToSignup = { 
                            authError = null
                            backStack.add(Route.Signup) 
                        }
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
                                when (result) {
                                    is com.maxai.jarvis.data.repository.AuthResult.Success -> {
                                        // preferenceManager.signupUser is called inside repository
                                    }
                                    is com.maxai.jarvis.data.repository.AuthResult.Error -> {
                                        authError = result.message
                                    }
                                }
                                isLoading = false
                            }
                        },
                        onNavigateToLogin = { 
                            authError = null
                            backStack.add(Route.Login) 
                        }
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalPermissionsApi::class)
@Composable
fun MainContent(
    geminiKeyManager: GeminiKeyManager,
    preferenceManager: PreferenceManager,
    promptRegistry: SystemPromptRegistry,
    openChatSignal: Int = 0
) {
    val permissionsToRequest = mutableListOf(
        Manifest.permission.RECORD_AUDIO,
        Manifest.permission.CAMERA,
        Manifest.permission.READ_CONTACTS,
        Manifest.permission.SEND_SMS,
        Manifest.permission.CALL_PHONE,
        Manifest.permission.READ_PHONE_STATE,
        Manifest.permission.ANSWER_PHONE_CALLS,
        Manifest.permission.SET_ALARM,
        Manifest.permission.WRITE_CALENDAR
    )
    
    // Bluetooth permissions for Android 12+
    if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
        permissionsToRequest.add(Manifest.permission.BLUETOOTH_CONNECT)
        permissionsToRequest.add(Manifest.permission.BLUETOOTH_SCAN)
    }

    if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
        permissionsToRequest.add(Manifest.permission.POST_NOTIFICATIONS)
    }

    val permissionsState = rememberMultiplePermissionsState(permissionsToRequest)
    val hapticFeedback = androidx.compose.ui.platform.LocalHapticFeedback.current
    
    val context = androidx.compose.ui.platform.LocalContext.current
    // Request permissions on launch
    val coroutineScope = rememberCoroutineScope()
    androidx.compose.runtime.LaunchedEffect(permissionsState.allPermissionsGranted) {
        if (!permissionsState.allPermissionsGranted) {
            permissionsState.launchMultiplePermissionRequest()
        } else {
            Timber.d("All permissions granted. Checking Wake Word status.")
            coroutineScope.launch {
                if (preferenceManager.isWakeWordEnabled.first()) {
                    val intent = Intent(context, com.maxai.jarvis.service.MaxWakeWordService::class.java)
                    context.startForegroundService(intent)
                }
            }
        }
    }

    val backStack = rememberNavBackStack(Route.Settings)
    val isHeavySkin = remember { OEMManager.isHeavySkin() }
    val reducedMotion = com.maxai.jarvis.ui.theme.MaxTheme.reducedMotion

    LaunchedEffect(openChatSignal) {
        if (openChatSignal > 0) {
            val existingChatIndex = backStack.indexOfLast { it == Route.Chat }
            if (existingChatIndex >= 0) {
                while (backStack.size - 1 > existingChatIndex) {
                    backStack.removeAt(backStack.size - 1)
                }
            } else {
                backStack.add(Route.Chat)
            }
        }
    }
    
    NavDisplay(
        backStack = backStack,
        onBack = { if (backStack.size > 1) backStack.removeAt(backStack.size - 1) },
        transitionSpec = {
            if (reducedMotion || isHeavySkin) {
                val dur = com.maxai.jarvis.ui.theme.MotionSpecs.durationMs(240, reducedMotion)
                fadeIn(animationSpec = tween(dur)) togetherWith fadeOut(animationSpec = tween(dur))
            } else {
                val emphasizedEasing = CubicBezierEasing(0.2f, 0f, 0f, 1f)
                fadeIn(animationSpec = tween(300, easing = emphasizedEasing)) +
                        scaleIn(initialScale = 0.96f, animationSpec = tween(300, easing = emphasizedEasing)) togetherWith
                        fadeOut(animationSpec = tween(220))
            }
        }
    ) { route ->
        NavEntry(key = route) {
            when (route) {
                is Route.Chat -> {
                    ChatScreen(
                        onBack = { if (backStack.size > 1) backStack.removeAt(backStack.size - 1) },
                        onOpenCommandLibrary = { backStack.add(Route.CommandsLibrary) },
                        onOpenGeminiSetup = { backStack.add(Route.GeminiSetup) }
                    )
                }
                is Route.Settings -> {
                    AdaptiveSettingsScreen(
                        onNavigateToChat = { backStack.add(Route.Chat) },
                        onNavigateToLibrary = { backStack.add(Route.CommandsLibrary) },
                        onNavigateToGemini = { backStack.add(Route.GeminiSetup) },
                        onNavigateToKnowledgeBase = { backStack.add(Route.KnowledgeBase) },
                        onNavigateToSuggestions = { backStack.add(Route.Suggestions) },
                        onNavigateToProfile = { backStack.add(Route.Profile) },
                        onNavigateToHelp = { backStack.add(Route.Help) },
                        onNavigateToPrivacy = { backStack.add(Route.PrivacyPolicy) },
                        onNavigateToTerms = { backStack.add(Route.TermsOfService) }
                    )
                }
                is Route.KnowledgeBase -> {
                    KnowledgeBaseScreen(
                        onBack = { if (backStack.size > 1) backStack.removeAt(backStack.size - 1) }
                    )
                }
                is Route.Suggestions -> {
                    SuggestionScreen(
                        onBack = { if (backStack.size > 1) backStack.removeAt(backStack.size - 1) }
                    )
                }
                is Route.PersonalDetails -> {
                    PersonalDetailsScreen(
                        onBack = { if (backStack.size > 1) backStack.removeAt(backStack.size - 1) },
                        preferenceManager = preferenceManager
                    )
                }
                is Route.GeminiSetup -> {
                    GeminiSetupScreen(
                        keyManager = geminiKeyManager,
                        onBack = { if (backStack.size > 1) backStack.removeAt(backStack.size - 1) },
                        onNavigateToEval = { backStack.add(Route.EvalDashboard) }
                    )
                }
                is Route.CommandsLibrary -> {
                    CommandsLibraryScreen(
                        onBack = { if (backStack.size > 1) backStack.removeAt(backStack.size - 1) },
                        onCommandSelected = { /* Handle command selection if needed */ },
                        onCreateCustomCommand = {
                            try {
                                android.widget.Toast.makeText(context, "MAX AI: Button Clicked", android.widget.Toast.LENGTH_SHORT).show()
                                Timber.d("MaxAI: Button Clicked in MainActivity")
                                
                                hapticFeedback.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
                                
                                val isEnabled = com.maxai.jarvis.util.ServiceUtils.isAccessibilityServiceEnabled(context)
                                if (!isEnabled) {
                                    android.widget.Toast.makeText(context, "Sir, please enable MAX AI Accessibility Service.", android.widget.Toast.LENGTH_LONG).show()
                                    val intent = Intent(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS)
                                    context.startActivity(intent)
                                } else {
                                    val intent = Intent("com.maxai.jarvis.START_TEACHING").apply {
                                        setPackage(context.packageName)
                                        addFlags(Intent.FLAG_RECEIVER_FOREGROUND)
                                    }
                                    context.sendBroadcast(intent)
                                    android.widget.Toast.makeText(context, "Requesting MAX AI...", android.widget.Toast.LENGTH_SHORT).show()
                                }
                            } catch (e: Exception) {
                                Timber.e(e, "MaxAI: Click Error")
                            }
                        }
                    )
                }
                is Route.Help -> {
                    HelpScreen(
                        onBack = { if (backStack.size > 1) backStack.removeAt(backStack.size - 1) },
                        onNavigateToReport = { backStack.add(Route.ReportIssue) }
                    )
                }
                is Route.ReportIssue -> {
                    ReportIssueScreen(
                        onBack = { if (backStack.size > 1) backStack.removeAt(backStack.size - 1) },
                        preferenceManager = preferenceManager
                    )
                }
                is Route.Profile -> {
                    ProfileScreen(
                        onBack = { if (backStack.size > 1) backStack.removeAt(backStack.size - 1) },
                        onNavigateToPersonalDetails = { backStack.add(Route.PersonalDetails) }
                    )
                }
                is Route.EvalDashboard -> {
                    EvalDashboardScreen(
                        promptRegistry = promptRegistry,
                        onBack = { if (backStack.size > 1) backStack.removeAt(backStack.size - 1) }
                    )
                }
                is Route.PrivacyPolicy -> {
                    PrivacyPolicyScreen(
                        onBack = { if (backStack.size > 1) backStack.removeAt(backStack.size - 1) }
                    )
                }
                is Route.TermsOfService -> {
                    TermsOfServiceScreen(
                        onBack = { if (backStack.size > 1) backStack.removeAt(backStack.size - 1) }
                    )
                }
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
fun MainActivityPreview() {
    MAXAITheme {
        // Since it's a complex screen with navigation, a simple preview of the initial state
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
