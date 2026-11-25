package com.maxai.jarvis.service

import android.os.Bundle
import android.service.voice.VoiceInteractionSession
import android.service.voice.VoiceInteractionSessionService
import timber.log.Timber

/**
 * MaxVoiceInteractionSessionService: Handles the creation of assistant sessions.
 */
class MaxVoiceInteractionSessionService : VoiceInteractionSessionService() {
    override fun onNewSession(args: Bundle?): VoiceInteractionSession {
        Timber.d("Creating new VoiceInteractionSession")
        return MaxVoiceInteractionSession(this)
    }
}
