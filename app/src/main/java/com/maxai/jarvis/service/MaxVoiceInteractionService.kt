package com.maxai.jarvis.service

import android.service.voice.VoiceInteractionService
import timber.log.Timber

/**
 * MaxVoiceInteractionService: The entry point for the system assistant.
 * Registering this allows MAX AI to be set as the default "Digital Assistant App".
 */
class MaxVoiceInteractionService : VoiceInteractionService() {
    override fun onReady() {
        super.onReady()
        Timber.d("MaxVoiceInteractionService is ready.")
    }
}
