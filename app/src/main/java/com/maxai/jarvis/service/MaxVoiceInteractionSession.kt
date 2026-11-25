package com.maxai.jarvis.service

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.service.voice.VoiceInteractionSession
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
        
        // Broadcast to start the assistant pill
        val intent = Intent("com.maxai.jarvis.EXECUTE_COMMAND")
        intent.putExtra("command", "max ai")
        intent.setPackage(context.packageName)
        context.sendBroadcast(intent)
        
        // Hide the system's own session window if we are using our custom overlay
        finish()
    }
}
