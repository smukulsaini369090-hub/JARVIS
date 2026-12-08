package com.maxai.jarvis.util

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.telephony.SmsManager
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import timber.log.Timber

object SecurityManager {

    internal data class EmergencyActionPlan(
        val sendSms: Boolean,
        val callIntentAction: String
    )

    internal fun selectEmergencyActionPlan(
        supportsDirectTelephony: Boolean,
        hasSendSmsPermission: Boolean,
        hasCallPhonePermission: Boolean
    ): EmergencyActionPlan {
        return EmergencyActionPlan(
            sendSms = supportsDirectTelephony && hasSendSmsPermission,
            callIntentAction = if (supportsDirectTelephony && hasCallPhonePermission) {
                Intent.ACTION_CALL
            } else {
                Intent.ACTION_DIAL
            }
        )
    }

    private var lastTriggerTime = 0L
    private const val COOLDOWN_MS = 10000L // 10 seconds cooldown for SOS

    /**
     * Triggers an emergency SOS workflow, cleanly downgrading to ACTION_DIAL when
     * direct telephony permissions are stripped or denied (e.g., Play flavor).
     */
    @JvmOverloads
    fun triggerSOS(context: Context, supportsDirectTelephony: Boolean = true) {
        val currentTime = System.currentTimeMillis()
        if (currentTime - lastTriggerTime < COOLDOWN_MS) {
            Timber.v("SOS already triggered recently, skipping duplicate.")
            return
        }
        lastTriggerTime = currentTime

        val sosContact = "112"
        val plan = selectEmergencyActionPlan(
            supportsDirectTelephony = supportsDirectTelephony,
            hasSendSmsPermission = ContextCompat.checkSelfPermission(context, Manifest.permission.SEND_SMS) == PackageManager.PERMISSION_GRANTED,
            hasCallPhonePermission = ContextCompat.checkSelfPermission(context, Manifest.permission.CALL_PHONE) == PackageManager.PERMISSION_GRANTED
        )
        Timber.i("EMERGENCY SOS TRIGGERED: Notifying $sosContact (directTelephony=$supportsDirectTelephony)")

        if (plan.sendSms) {
            runCatching {
                val smsManager = context.getSystemService(SmsManager::class.java)
                val message = "EMERGENCY ALERT! I need help. This is an automated message from MAX AI Assistant."
                smsManager?.sendTextMessage(sosContact, null, message, null, null)
                Timber.d("Emergency SMS sent to $sosContact")
            }.onFailure { err ->
                Timber.e(err, "Emergency SMS failed")
            }
        }

        if (plan.callIntentAction == Intent.ACTION_CALL) {
            val callIntent = Intent(Intent.ACTION_CALL).apply {
                data = "tel:$sosContact".toUri()
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (RestrictedSettingsHelper.safeStartActivity(context, callIntent, "Emergency Call")) {
                speak(context, "Emergency SOS triggered. Calling $sosContact")
                return
            }
        }

        val dialIntent = Intent(Intent.ACTION_DIAL).apply {
            data = "tel:$sosContact".toUri()
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        if (RestrictedSettingsHelper.safeStartActivity(context, dialIntent, "Emergency Dialer")) {
            speak(context, "Opening emergency dialer for $sosContact.")
        } else {
            speak(context, "Unable to open phone dialer on this device.")
        }
    }

    private fun speak(context: Context, text: String) {
        val intent = Intent("com.maxai.jarvis.SPEAK").apply {
            setPackage(context.packageName)
            putExtra("text", text)
        }
        context.sendBroadcast(intent, "com.maxai.jarvis.permission.INTERNAL_COMMAND")
    }
}
