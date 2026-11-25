package com.maxai.jarvis

import android.app.Application
import com.google.firebase.FirebaseApp
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory
import com.google.firebase.appcheck.playintegrity.PlayIntegrityAppCheckProviderFactory
import com.maxai.jarvis.data.repository.AiRepository
import com.maxai.jarvis.util.*
import dagger.hilt.android.HiltAndroidApp
import timber.log.Timber
import javax.inject.Inject

@HiltAndroidApp
class MaxAiApp : Application() {

    @Inject lateinit var aiRepository: AiRepository

    override fun onCreate() {
        super.onCreate()
        
        // Initialize Firebase safely
        try {
            if (FirebaseApp.getApps(this).isEmpty()) {
                FirebaseApp.initializeApp(this)
            }

            // Initialize Firebase App Check with Play Integrity (and Debug provider for local builds)
            if (FirebaseApp.getApps(this).isNotEmpty()) {
                val firebaseAppCheck = FirebaseAppCheck.getInstance()
                if (BuildConfig.DEBUG) {
                    firebaseAppCheck.installAppCheckProviderFactory(
                        DebugAppCheckProviderFactory.getInstance()
                    )
                    Timber.d("Firebase App Check initialized with DebugAppCheckProviderFactory")
                } else {
                    firebaseAppCheck.installAppCheckProviderFactory(
                        PlayIntegrityAppCheckProviderFactory.getInstance()
                    )
                    Timber.d("Firebase App Check initialized with PlayIntegrityAppCheckProviderFactory")
                }
            }
        } catch (e: Exception) {
            Timber.e(e, "Firebase initialization handled safely: ${e.message}")
        }

        if (BuildConfig.DEBUG) {
            Timber.plant(Timber.DebugTree())
        }
        
        CpuProfiler.init()
        IoProfiler.init(this)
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
