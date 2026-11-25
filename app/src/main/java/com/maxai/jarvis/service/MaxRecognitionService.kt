package com.maxai.jarvis.service

import android.content.Intent
import android.speech.RecognitionService
import timber.log.Timber

/**
 * MaxRecognitionService: Implementation of RecognitionService required by VoiceInteractionService.
 */
class MaxRecognitionService : RecognitionService() {
    override fun onStartListening(recognizerIntent: Intent?, listener: Callback?) {
        Timber.d("RecognitionService: onStartListening")
    }

    override fun onCancel(listener: Callback?) {
        Timber.d("RecognitionService: onCancel")
    }

    override fun onStopListening(listener: Callback?) {
        Timber.d("RecognitionService: onStopListening")
    }
}
