package com.maxai.jarvis

import android.app.Application
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.StrictMode
import androidx.core.content.ContextCompat
import com.google.firebase.FirebaseApp
import com.google.firebase.appcheck.FirebaseAppCheck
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

    @Inject lateinit var voiceAssistantController: VoiceAssistantController
    private val appInitScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val externalTriggerReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == "com.maxai.jarvis.ACTIVATE_LISTENER") {
                Timber.d("MaxAiApp: ACTIVATE_LISTENER received")
                voiceAssistantController.toggleFromExternalTrigger()
            }
        }
    }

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
            StrictMode.setThreadPolicy(
                StrictMode.ThreadPolicy.Builder()
                    .detectDiskReads()
                    .detectDiskWrites()
                    .detectNetwork()
                    .penaltyLog()
                    .build()
            )
            StrictMode.setVmPolicy(
                StrictMode.VmPolicy.Builder()
                    .detectLeakedClosableObjects()
                    .detectActivityLeaks()
                    .penaltyLog()
                    .build()
            )
        }
        
        CpuProfiler.init()
        appInitScope.launch {
            GpuProfiler.getGpuTier()
            IoProfiler.init(this@MaxAiApp)
        }
        MemoryOptimizer.init(this)
        ThermalMonitor.init(this)
        registerInternalVoiceTriggerReceiver()
        setupGlobalExceptionHandler()
    }

    private fun registerInternalVoiceTriggerReceiver() {
        val filter = IntentFilter("com.maxai.jarvis.ACTIVATE_LISTENER")
        ContextCompat.registerReceiver(
            this,
            externalTriggerReceiver,
            filter,
            ServiceUtils.INTERNAL_COMMAND_PERMISSION,
            null,
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        MemoryOptimizer.handleTrimMemory(level) {
            Timber.w("Proactive Memory Defense: Releasing AI resources (Level: $level)")
            MessageParser.forceUnload()
        }
    }

    private fun setupGlobalExceptionHandler() {
        val defaultHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            if (!isOutOfMemoryCauseChain(throwable)) {
                InstitutionalLogger.error("CRITICAL CRASH in ${thread.name}", throwable)
                InstitutionalLogger.dumpLogsToFile(cacheDir)
            }
            defaultHandler?.uncaughtException(thread, throwable)
        }
    }

    companion object {
        private const val MAX_CAUSE_CHAIN_DEPTH = 8

        /**
         * Cycle-safe walk up to [MAX_CAUSE_CHAIN_DEPTH] causes to avoid heap allocation
         * or disk writes when handling direct or wrapped [OutOfMemoryError] crashes.
         */
        internal fun isOutOfMemoryCauseChain(throwable: Throwable?): Boolean {
            var current = throwable
            val visited = mutableListOf<Throwable>()
            var depth = 0
            while (current != null && depth < MAX_CAUSE_CHAIN_DEPTH) {
                if (current is OutOfMemoryError) return true
                if (visited.any { it === current }) return false
                visited.add(current)
                current = current.cause
                depth++
            }
            return false
        }
    }
}
