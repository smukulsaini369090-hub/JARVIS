package com.maxai.jarvis.util

import android.content.Context
import android.content.Intent
import android.speech.tts.TextToSpeech
import java.util.Locale

object VoicePackManager {

    /**
     * Checks if Hindi (India) voice data is available on the device.
     * Note: This usually requires a TTS instance, so we provide a helper to launch settings.
     */
    fun getInstallTtsIntent(): Intent {
        return Intent(TextToSpeech.Engine.ACTION_INSTALL_TTS_DATA)
    }

    /**
     * Opens the standard Google TTS voice data download page for Hindi.
     * Since there's no direct deep link to a specific language download, 
     * we open the main TTS settings as the most reliable path.
     */
    fun getTtsSettingsIntent(): Intent {
        return Intent("com.android.settings.TTS_SETTINGS")
    }

    fun isHindiSupported(tts: TextToSpeech?): Boolean {
        if (tts == null) return false
        val hindiLocale = Locale.Builder().setLanguage("hi").setRegion("IN").build()
        val result = tts.isLanguageAvailable(hindiLocale)
        return result >= TextToSpeech.LANG_AVAILABLE
    }

    /**
     * Returns true if a high-quality (non-network) Hindi voice is found.
     */
    fun hasOfflineHindiVoice(tts: TextToSpeech?): Boolean {
        if (tts == null) return false
        return tts.voices?.any { 
            it.locale.language == "hi" && !it.isNetworkConnectionRequired 
        } ?: false
    }
}
