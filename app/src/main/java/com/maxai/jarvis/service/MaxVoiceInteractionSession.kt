package com.maxai.jarvis.service

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.service.voice.VoiceInteractionSession
import com.maxai.jarvis.util.ServiceUtils
import timber.log.Timber

/**
 * MaxVoiceInteractionSession: Represents a single assistant interaction.
 * This can show the overlay when triggered.
 */
class MaxVoiceInteractionSession(context: Context) : VoiceInteractionSession(context) {
    override fun onCreate() {
        super.onCreate()
        Timber.d("VoiceInteractionSession created")
    }

    override fun onShow(args: Bundle?, showFlags: Int) {
        super.onShow(args, showFlags)
        Timber.d("VoiceInteractionSession showing. Triggering overlay.")
        
        // Trigger voice overlay/listening whether Accessibility is enabled or in fallback overlay mode
        val intent = Intent("com.maxai.jarvis.ACTIVATE_LISTENER").apply {
            setPackage(context.packageName)
        }
        context.sendBroadcast(intent, ServiceUtils.INTERNAL_COMMAND_PERMISSION)
        
        // Hide the system's own session window if we are using our custom overlay
        finish()
    }
}
