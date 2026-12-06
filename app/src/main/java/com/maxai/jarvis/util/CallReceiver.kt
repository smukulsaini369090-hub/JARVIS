package com.maxai.jarvis.util

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.telephony.TelephonyManager
import timber.log.Timber
import java.util.concurrent.atomic.AtomicLong

class CallReceiver : BroadcastReceiver() {

    companion object {
        private const val RING_DEDUP_WINDOW_MS = 1500L
        private val lastAnonymousRingAtMs = AtomicLong(0L)
    }

    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action != TelephonyManager.ACTION_PHONE_STATE_CHANGED) return
        val state = intent.getStringExtra(TelephonyManager.EXTRA_STATE) ?: return
        @Suppress("DEPRECATION")
        val incomingNumber = intent.getStringExtra(TelephonyManager.EXTRA_INCOMING_NUMBER)
            ?.takeIf { it.isNotBlank() }

        Timber.d("Phone State: $state")
        if (state == TelephonyManager.EXTRA_STATE_RINGING) {
            val now = System.currentTimeMillis()
            if (incomingNumber == null) {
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
                putExtra("phoneNumber", incomingNumber ?: "Incoming caller")
            }
            context.sendBroadcast(callIntent)
        }
    }
}
