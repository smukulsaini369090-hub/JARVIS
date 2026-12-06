package com.maxai.jarvis

import android.app.Application
import com.google.firebase.FirebaseApp
import com.google.firebase.appcheck.FirebaseAppCheck
import com.maxai.jarvis.data.repository.AiRepository
import com.maxai.jarvis.util.*
import dagger.hilt.android.HiltAndroidApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import timber.log.Timber
import javax.inject.Inject

@HiltAndroidApp
class MaxAiApp : Application() {

    @Inject lateinit var aiRepository: AiRepository
    private val appInitScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        
        // Initialize Firebase safely
        try {
            if (FirebaseApp.getApps(this).isEmpty()) {
                FirebaseApp.initializeApp(this)
            }

            if (FirebaseApp.getApps(this).isNotEmpty()) {
                AppCheckInstaller.install(FirebaseAppCheck.getInstance())
            }
        } catch (e: Exception) {
            Timber.e(e, "Firebase initialization handled safely: ${e.message}")
        }

        if (BuildConfig.DEBUG) {
            Timber.plant(Timber.DebugTree())
        }
        
        CpuProfiler.init()
        appInitScope.launch {
            GpuProfiler.getGpuTier()
            IoProfiler.init(this@MaxAiApp)
        }
        MemoryOptimizer.init(this)
        ThermalMonitor.init(this)
        setupGlobalExceptionHandler()
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        MemoryOptimizer.handleTrimMemory(level) {
            Timber.w("Proactive Memory Defense: Releasing AI resources (Level: $level)")
            aiRepository.forceUnload()
        }
    }

    private fun setupGlobalExceptionHandler() {
        val defaultHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            InstitutionalLogger.error("CRITICAL CRASH in $thread", throwable)
            InstitutionalLogger.dumpLogsToFile(cacheDir)
            defaultHandler?.uncaughtException(thread, throwable)
        }
    }
}
