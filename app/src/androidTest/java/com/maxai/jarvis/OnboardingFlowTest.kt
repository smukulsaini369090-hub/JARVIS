package com.maxai.jarvis

import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.maxai.jarvis.util.PreferenceManager
import com.maxai.jarvis.util.TestStateUtility
import kotlinx.coroutines.runBlocking
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class OnboardingFlowTest {

    @get:Rule
    val composeTestRule = createAndroidComposeRule<MainActivity>()

    private lateinit var preferenceManager: PreferenceManager

    @Before
    fun setup() {
        TestStateUtility.clearAllData()
        preferenceManager = TestStateUtility.getPreferenceManager(
            InstrumentationRegistry.getInstrumentation().targetContext
        )
    }

    private fun waitUntilNodeExists(tag: String, timeout: Long = 10000) {
        composeTestRule.waitUntil(timeout) {
            composeTestRule.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()
        }
    }

    @Test
    fun testOnboardingSequence() {
        // 1. Splash Screen happens automatically, wait for Disclosure
        waitUntilNodeExists("disclosure_screen")
        
        composeTestRule.onNodeWithText("Prominent Disclosure", substring = true).assertIsDisplayed()
        composeTestRule.onNodeWithText("Agree & Continue", substring = true).performClick()

        // 2. Signup Screen
        // Add a small delay for navigation transition
        composeTestRule.waitForIdle()
        
        waitUntilNodeExists("signup_screen")
        composeTestRule.onNodeWithText("Create Account").assertIsDisplayed()
        composeTestRule.onNodeWithText("Initialize account").assertIsDisplayed()
        composeTestRule.onNodeWithText("Continue with Google").assertIsDisplayed()

        composeTestRule.onNodeWithText("Full Name").performTextInput("Test User")
        composeTestRule.onNodeWithText("Email Address").performTextInput("onboarding@test.com")
        composeTestRule.onNode(hasText("Password") and !hasText("Confirm")).performTextInput("StrongPass123!")
        composeTestRule.onNodeWithText("Confirm Password").performTextInput("StrongPass123!")

        composeTestRule.onNode(hasText("Sign Up") and hasClickAction()).performClick()

        // 3. Main Dashboard (Settings)
        waitUntilNodeExists("settings_screen")
        composeTestRule.onNodeWithText("MAX AI Settings", substring = true).assertIsDisplayed()
    }

    @Test
    fun testLoginFlowForExistingUser() {
        // Seed real Room + DataStore user record cleanly
        TestStateUtility.seedUser(
            name = "Existing User",
            email = "existing@test.com",
            password = "pass123",
            loggedIn = false
        )

        // Wait for Login screen (since email is saved)
        waitUntilNodeExists("login_screen")
        
        composeTestRule.onNodeWithText("Welcome back").assertIsDisplayed()
        composeTestRule.onNodeWithText("Continue with Google").assertIsDisplayed()
        composeTestRule.onNodeWithText("Email Address").assertTextContains("existing@test.com")

        composeTestRule.onNodeWithText("Password").performTextInput("pass123")
        composeTestRule.onNode(
            hasText("Sign In") and hasClickAction() and SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button)
        ).performClick()

        // Verify Dashboard
        waitUntilNodeExists("settings_screen")
    }
}
