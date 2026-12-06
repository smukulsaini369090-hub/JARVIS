package com.maxai.jarvis

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.maxai.jarvis.util.TestStateUtility
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SeedStateTest {

    @Test
    fun seedLoggedInState() {
        TestStateUtility.seedUser(
            name = "Stress Tester",
            email = "stress@maxai.com",
            password = "chaos123",
            loggedIn = true
        )
    }
}
