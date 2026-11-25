package com.maxai.jarvis

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.maxai.jarvis.util.PreferenceManager
import com.maxai.jarvis.util.TestStateUtility
import kotlinx.coroutines.runBlocking
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SeedStateTest {

    @Test
    fun seedLoggedInState() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val preferenceManager = TestStateUtility.getPreferenceManager(context)
        runBlocking {
            preferenceManager.setDisclosureAgreed(true)
            preferenceManager.signupUser("Stress Tester", "stress@maxai.com", "chaos123")
            preferenceManager.setLoggedIn(true)
        }
    }
}
