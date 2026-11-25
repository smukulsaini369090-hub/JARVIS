package com.maxai.jarvis.util

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.telephony.TelephonyManager
import timber.log.Timber

class CallReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == TelephonyManager.ACTION_PHONE_STATE_CHANGED) {
            val state = intent.getStringExtra(TelephonyManager.EXTRA_STATE)
            val incomingNumber = intent.getStringExtra(TelephonyManager.EXTRA_INCOMING_NUMBER)

            Timber.d("Phone State: $state, Number: $incomingNumber")

            if (state == TelephonyManager.EXTRA_STATE_RINGING) {
                // Broadcast to Accessibility Service
                val callIntent = Intent("com.maxai.jarvis.NEW_CALL").apply {
                    setPackage(context.packageName)
                    putExtra("phoneNumber", incomingNumber ?: "Unknown")
                }
                context.sendBroadcast(callIntent)
            }
        }
    }
}
