package com.maxai.jarvis.util

import android.content.Context
import androidx.test.platform.app.InstrumentationRegistry
import com.maxai.jarvis.data.db.AppDatabase
import com.maxai.jarvis.data.repository.AuthRepository
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.runBlocking

object TestStateUtility {

    @EntryPoint
    @InstallIn(SingletonComponent::class)
    interface TestAppEntryPoint {
        fun preferenceManager(): PreferenceManager
        fun authRepository(): AuthRepository
        fun appDatabase(): AppDatabase
    }

    private fun entryPoint(context: Context): TestAppEntryPoint {
        val appContext = context.applicationContext ?: context
        return EntryPointAccessors.fromApplication(appContext, TestAppEntryPoint::class.java)
    }

    fun getPreferenceManager(context: Context): PreferenceManager {
        return entryPoint(context).preferenceManager()
    }

    /**
     * Programmatically seeds both Room user credentials and encrypted preferences.
     */
    fun seedUser(
        name: String = "Stress Test User",
        email: String = "chaos@maxai.com",
        password: String = "chaos123",
        loggedIn: Boolean = true
    ) {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val ep = entryPoint(context)
        runBlocking {
            ep.appDatabase().userDao().deleteAllUsers()
            ep.preferenceManager().clearAllData()
            ep.preferenceManager().setDisclosureAgreed(true)
            ep.authRepository().signup(name, email, password)
            ep.preferenceManager().setLoggedIn(loggedIn)
        }
    }

    /**
     * Programmatically seeds the app into an authenticated state bypassing Disclosure and Login.
     */
    fun seedLoggedInState() {
        seedUser(loggedIn = true)
    }

    /**
     * Clears both Room user records and encrypted preferences for a clean onboarding start.
     */
    fun clearAllData() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val ep = entryPoint(context)
        runBlocking {
            ep.appDatabase().userDao().deleteAllUsers()
            ep.preferenceManager().clearAllData()
        }
    }
}
