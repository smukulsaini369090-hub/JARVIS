package com.maxai.jarvis

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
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
        TestStateUtility.clearAllData()

        // Grant essential permissions
        val uiAutomation = InstrumentationRegistry.getInstrumentation().uiAutomation
        val packageName = context.packageName
        val permissions = buildList {
            add("android.permission.RECORD_AUDIO")
            add("android.permission.CAMERA")
            add("android.permission.READ_CONTACTS")
            if (BuildConfig.DISTRIBUTION_CHANNEL == "direct") {
                add("android.permission.SEND_SMS")
                add("android.permission.CALL_PHONE")
            }
        }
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
        // 1. Bypass Auth Screens via real Room + DataStore seed
        TestStateUtility.seedUser(
            name = "Stress Tester",
            email = "stress@maxai.com",
            password = "chaos123",
            loggedIn = true
        )

        // Wait for Settings Screen
        safeWaitUntil(20000) {
            composeTestRule.onAllNodesWithTag("settings_screen").fetchSemanticsNodes().isNotEmpty()
        }

        // 2. Verify System Status Persistence
        composeTestRule.onNodeWithText("System Status", substring = true).assertIsDisplayed()
        composeTestRule.onNodeWithText("Accessibility Service", substring = true).assertIsDisplayed()

        // 3. Test Command Library Categories
        composeTestRule.onNodeWithTag("settings_list")
            .performScrollToNode(hasText("Command Library", substring = true))
        composeTestRule.onNodeWithText("Command Library", substring = true).performClick()
        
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
        
        composeTestRule.onNodeWithTag("settings_list")
            .performScrollToNode(hasText("Command Library", substring = true))
        composeTestRule.onNodeWithText("Command Library", substring = true).performClick()
    }

    @Test
    fun testNavigationToHelpAndReport() {
        TestStateUtility.seedUser(
            name = "Tester",
            email = "test@maxai.com",
            password = "pass",
            loggedIn = true
        )

        safeWaitUntil(20000) {
            composeTestRule.onAllNodesWithTag("settings_screen").fetchSemanticsNodes().isNotEmpty()
        }

        composeTestRule.onNodeWithTag("settings_list")
            .performScrollToNode(hasText("Help and support", substring = true))
        composeTestRule.onNodeWithText("Help and support", substring = true).performClick()

        safeWaitUntil {
            composeTestRule.onAllNodesWithText("Setup Guide & Help", substring = true).fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onNodeWithText("Report an Issue", substring = true).performScrollTo().performClick()
        safeWaitUntil {
            composeTestRule.onAllNodesWithText("Prepare Email / Share Report", substring = true).fetchSemanticsNodes().isNotEmpty()
        }
    }
}
