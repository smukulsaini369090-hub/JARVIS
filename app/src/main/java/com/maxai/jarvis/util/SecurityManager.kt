package com.maxai.jarvis.util

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.telephony.SmsManager
import timber.log.Timber

object SecurityManager {

    private var lastTriggerTime = 0L
    private const val COOLDOWN_MS = 10000L // 10 seconds cooldown for SOS

    /**
     * Triggers an emergency SOS call.
     */
    fun triggerSOS(context: Context) {
        val currentTime = System.currentTimeMillis()
        if (currentTime - lastTriggerTime < COOLDOWN_MS) {
            Timber.v("SOS already triggered recently, skipping duplicate.")
            return
        }
        lastTriggerTime = currentTime
        
        val sosContact = "112"
        
        Timber.i("EMERGENCY SOS TRIGGERED: Notifying $sosContact")
        
        // 1. Send Emergency SMS
        try {
            val smsManager = context.getSystemService(SmsManager::class.java)
            val message = "EMERGENCY ALERT! I need help. My location: (GPS logic would go here). This is an automated message from MAX AI Assistant."
            smsManager.sendTextMessage(sosContact, null, message, null, null)
            Timber.d("Emergency SMS sent to $sosContact")
        } catch (e: Exception) {
            Timber.e(e, "SMS Failed")
        }

        // 2. Initiate Call
        val intent = Intent(Intent.ACTION_CALL).apply {
            data = Uri.parse("tel:$sosContact")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        
        try {
            context.startActivity(intent)
            speak(context, "Emergency SOS triggered. Calling $sosContact")
        } catch (e: Exception) {
            Timber.e(e, "Failed to initiate SOS call")
            // Fallback to dialer if CALL_PHONE permission is missing
            val dialIntent = Intent(Intent.ACTION_DIAL).apply {
                data = Uri.parse("tel:$sosContact")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(dialIntent)
        }
    }

    private fun speak(context: Context, text: String) {
        val intent = Intent("com.maxai.jarvis.SPEAK").apply {
            setPackage(context.packageName)
            putExtra("text", text)
        }
        context.sendBroadcast(intent)
    }
}
