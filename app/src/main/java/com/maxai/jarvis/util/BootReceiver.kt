package com.maxai.jarvis.util

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import timber.log.Timber

@AndroidEntryPoint
class BootReceiver : BroadcastReceiver() {
    
    @Inject lateinit var preferenceManager: PreferenceManager
    
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action
        if (action == Intent.ACTION_BOOT_COMPLETED || action == "android.intent.action.QUICKBOOT_POWERON") {
            Timber.d("Device rebooted. Checking MAX AI Wake Word status.")
            
            CoroutineScope(Dispatchers.IO).launch {
                val isEnabled = preferenceManager.isWakeWordEnabled.first()
                if (isEnabled) {
                    Timber.d("Wake Word was enabled. Starting service.")
                    val serviceIntent = Intent(context, com.maxai.jarvis.service.MaxWakeWordService::class.java)
                    runCatching {
                        context.startForegroundService(serviceIntent)
                    }.onFailure { e ->
                        Timber.e(e, "Failed to auto-start WakeWordService on boot")
                    }
                }
            }
        }
    }
}
