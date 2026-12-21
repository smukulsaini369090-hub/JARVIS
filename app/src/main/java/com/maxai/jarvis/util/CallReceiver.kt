package com.maxai.jarvis.util

import android.Manifest
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.telephony.TelephonyManager
import androidx.core.content.ContextCompat
import timber.log.Timber
import java.util.concurrent.atomic.AtomicLong

class CallReceiver : BroadcastReceiver() {

    companion object {
        private const val RING_DEDUP_WINDOW_MS = 1500L
        private const val MAX_CALLER_LENGTH = 24
        private val lastAnonymousRingAtMs = AtomicLong(0L)
        private val STRICT_PHONE_PATTERN = Regex("""^[0-9+\-()*# ]{3,24}$""")

        internal fun sanitizeCallerNumber(raw: String?): String {
            if (raw.isNullOrBlank()) return "Incoming caller"
            val candidate = raw.trim()
                .let { if (it.startsWith("tel:", ignoreCase = true)) it.drop(4) else it }
                .replace(Regex("""\s+"""), " ")
                .trim()
            if (candidate.length > MAX_CALLER_LENGTH) return "Incoming caller"
            if (!STRICT_PHONE_PATTERN.matches(candidate)) return "Incoming caller"
            return if (candidate.any { it.isDigit() }) candidate else "Incoming caller"
        }

        internal fun resolveVerifiedWakeWordCallAction(
            action: String?,
            extraState: String?,
            hasReadPhoneState: Boolean,
            systemCallState: Int?
        ): String? {
            if (action != TelephonyManager.ACTION_PHONE_STATE_CHANGED) return null
            if (!hasReadPhoneState || systemCallState == null) return null
            return when (extraState) {
                TelephonyManager.EXTRA_STATE_RINGING ->
                    if (systemCallState == TelephonyManager.CALL_STATE_RINGING) {
                        "com.maxai.jarvis.CALL_STATE_ACTIVE"
                    } else {
                        null
                    }
                TelephonyManager.EXTRA_STATE_OFFHOOK ->
                    if (systemCallState == TelephonyManager.CALL_STATE_OFFHOOK) {
                        "com.maxai.jarvis.CALL_STATE_ACTIVE"
                    } else {
                        null
                    }
                TelephonyManager.EXTRA_STATE_IDLE ->
                    if (systemCallState == TelephonyManager.CALL_STATE_IDLE) {
                        "com.maxai.jarvis.CALL_STATE_IDLE"
                    } else {
                        null
                    }
                else -> null
            }
        }

        internal fun shouldDispatchIncomingCall(
            action: String?,
            extraState: String?,
            hasReadPhoneState: Boolean,
            systemCallState: Int?
        ): Boolean {
            if (action != TelephonyManager.ACTION_PHONE_STATE_CHANGED) return false
            if (extraState != TelephonyManager.EXTRA_STATE_RINGING) return false
            if (!hasReadPhoneState) return false
            return systemCallState == TelephonyManager.CALL_STATE_RINGING
        }
    }

    override fun onReceive(context: Context, intent: Intent?) {
        val state = intent?.getStringExtra(TelephonyManager.EXTRA_STATE) ?: return
        val hasReadPhoneState = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_PHONE_STATE
        ) == PackageManager.PERMISSION_GRANTED

        val systemCallState = if (hasReadPhoneState) {
            runCatching {
                @Suppress("DEPRECATION")
                (context.getSystemService(Context.TELEPHONY_SERVICE) as? TelephonyManager)?.callState
            }.getOrNull()
        } else null

        Timber.d("Phone State: $state (verified=$hasReadPhoneState)")

        // Gate both CALL_STATE_ACTIVE and CALL_STATE_IDLE behind READ_PHONE_STATE and live callState
        // so untrusted apps cannot spoof PHONE_STATE broadcasts to DoS wake-word listening.
        val verifiedWakeAction = resolveVerifiedWakeWordCallAction(
            action = intent.action,
            extraState = state,
            hasReadPhoneState = hasReadPhoneState,
            systemCallState = systemCallState
        )
        if (verifiedWakeAction != null) {
            val callStateIntent = Intent(verifiedWakeAction).apply {
                setPackage(context.packageName)
            }
            context.sendBroadcast(callStateIntent, ServiceUtils.INTERNAL_COMMAND_PERMISSION)
        }

        if (!shouldDispatchIncomingCall(intent.action, state, hasReadPhoneState, systemCallState)) {
            return
        }

        @Suppress("DEPRECATION")
        val rawNumber = intent.getStringExtra(TelephonyManager.EXTRA_INCOMING_NUMBER)
        val safeCaller = sanitizeCallerNumber(rawNumber)

        val now = System.currentTimeMillis()
        if (safeCaller == "Incoming caller") {
            val prev = lastAnonymousRingAtMs.get()
            if (now - prev < RING_DEDUP_WINDOW_MS) {
                return
            }
            lastAnonymousRingAtMs.set(now)
        } else {
            lastAnonymousRingAtMs.set(now)
        }

        val callIntent = Intent("com.maxai.jarvis.NEW_CALL").apply {
            setPackage(context.packageName)
            putExtra("phoneNumber", safeCaller)
        }
        context.sendBroadcast(callIntent, ServiceUtils.INTERNAL_COMMAND_PERMISSION)
    }
}
