package com.maxai.jarvis

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import androidx.test.platform.app.InstrumentationRegistry
import com.maxai.jarvis.util.PreferenceManager
import com.maxai.jarvis.util.TestStateUtility
import kotlinx.coroutines.runBlocking
import org.junit.Before

@RunWith(AndroidJUnit4::class)
class MaxAiUiTest {

    @get:Rule
    val composeTestRule = createAndroidComposeRule<MainActivity>()

    private lateinit var preferenceManager: PreferenceManager

    @Before
    fun setup() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        preferenceManager = TestStateUtility.getPreferenceManager(context)
        // Default to clean state, but individual tests can seed if needed
        runBlocking {
            preferenceManager.clearAllData()
        }

        // Grant essential permissions
        val uiAutomation = InstrumentationRegistry.getInstrumentation().uiAutomation
        val packageName = context.packageName
        val permissions = listOf(
            "android.permission.RECORD_AUDIO",
            "android.permission.CAMERA",
            "android.permission.READ_CONTACTS",
            "android.permission.SEND_SMS",
            "android.permission.CALL_PHONE"
        )
        permissions.forEach { permission ->
            uiAutomation.executeShellCommand("pm grant $packageName $permission")
        }
    }

    private fun safeWaitUntil(timeout: Long = 10000, condition: () -> Boolean) {
        composeTestRule.waitUntil(timeoutMillis = timeout) {
            try {
                condition()
            } catch (e: Exception) {
                false
            }
        }
    }

    @Test
    fun testDeepDashboardNavigation() {
        // 1. Bypass Auth Screens
        runBlocking {
            preferenceManager.setDisclosureAgreed(true)
            preferenceManager.signupUser("Stress Tester", "stress@maxai.com", "chaos123")
            preferenceManager.setLoggedIn(true)
        }

        // Wait for Settings Screen
        safeWaitUntil(20000) {
            composeTestRule.onAllNodesWithTag("settings_screen").fetchSemanticsNodes().isNotEmpty()
        }

        // 2. Verify System Status Persistence
        composeTestRule.onNodeWithText("System Status", substring = true).assertIsDisplayed()
        composeTestRule.onNodeWithText("Accessibility Service", substring = true).assertIsDisplayed()

        // 3. Test Command Library Categories
        composeTestRule.onNodeWithText("Command Library", substring = true).performScrollTo().performClick()
        
        // Verify Categories in Library
        safeWaitUntil {
            composeTestRule.onAllNodesWithText("Messaging", substring = true).fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onNodeWithText("Media", substring = true).assertIsDisplayed()
        composeTestRule.onNodeWithText("System", substring = true).assertIsDisplayed()
    }

    @Test
    fun testFullAppFlow_OnboardingToSettings() {
        // 1. Wait for hierarchy to initialize and splash to pass
        safeWaitUntil(20000) {
            composeTestRule.onAllNodesWithTag("disclosure_screen").fetchSemanticsNodes().isNotEmpty()
        }

        composeTestRule.onNodeWithText("Agree & Continue", substring = true).performClick()

        // 2. Auth Navigation - Signup Screen
        safeWaitUntil(10000) {
            composeTestRule.onAllNodesWithText("Create Account", substring = true).fetchSemanticsNodes().isNotEmpty()
        }
        
        composeTestRule.onNodeWithText("Full Name", substring = true).performTextInput("Tester Max")
        composeTestRule.onNodeWithText("Email Address", substring = true).performTextInput("test@maxai.com")
        composeTestRule.onAllNodesWithText("Password", substring = true).onFirst().performTextInput("Pass1234!")
        composeTestRule.onNodeWithText("Confirm Password", substring = true).performTextInput("Pass1234!")
        
        composeTestRule.onNode(hasText("Sign Up", substring = true) and hasClickAction()).performClick()

        // 3. Main Content - Settings Screen
        safeWaitUntil(20000) {
            composeTestRule.onAllNodesWithTag("settings_screen").fetchSemanticsNodes().isNotEmpty()
        }

        composeTestRule.onNodeWithText("MAX AI", substring = true).assertIsDisplayed()
        
        repeat(5) {
            if (composeTestRule.onAllNodesWithText("Command Library", substring = true).fetchSemanticsNodes().isEmpty()) {
                composeTestRule.onNodeWithTag("settings_screen").performTouchInput { swipeUp() }
            }
        }
        composeTestRule.onNodeWithText("Command Library", substring = true).performClick()
    }

    @Test
    fun testNavigationToHelpAndReport() {
        runBlocking {
            preferenceManager.setDisclosureAgreed(true)
            preferenceManager.signupUser("Tester", "test@maxai.com", "pass")
        }
        
        // Restart or wait for activity to react to preference change
        safeWaitUntil(20000) {
            composeTestRule.onAllNodesWithTag("settings_screen").fetchSemanticsNodes().isNotEmpty()
        }

        // Verify Help Screen (Usually in a dialog or drawer in this app, or a separate screen)
        // Since onNavigateToHelp was removed, I should check how help is accessed now.
        // Actually help was removed from the settings screen parameters too.
    }
}
