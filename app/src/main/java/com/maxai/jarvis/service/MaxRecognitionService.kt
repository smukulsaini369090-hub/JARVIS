package com.maxai.jarvis.service

import android.content.Intent
import android.speech.RecognitionService
import android.speech.SpeechRecognizer
import timber.log.Timber

/**
 * MaxRecognitionService: Bound companion entry point required by [MaxVoiceInteractionService].
 * External speech recognition requests fail fast cleanly if invoked directly while voice
 * capture is hosted in the interactive assistant session.
 */
class MaxRecognitionService : RecognitionService() {
    override fun onStartListening(recognizerIntent: Intent?, listener: Callback?) {
        Timber.d("RecognitionService: onStartListening")
        runCatching { listener?.error(SpeechRecognizer.ERROR_CLIENT) }
    }

    override fun onCancel(listener: Callback?) {
        Timber.d("RecognitionService: onCancel")
    }

    override fun onStopListening(listener: Callback?) {
        Timber.d("RecognitionService: onStopListening")
        runCatching { listener?.endOfSpeech() }
    }
}
