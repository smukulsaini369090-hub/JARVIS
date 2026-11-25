package com.maxai.jarvis.util

import android.annotation.SuppressLint
import android.content.Context
import android.telecom.TelecomManager
import timber.log.Timber

object CallManager {

    @SuppressLint("MissingPermission")
    fun answerCall(context: Context): Boolean {
        return try {
            val telecomManager = context.getSystemService(Context.TELECOM_SERVICE) as TelecomManager
            telecomManager.acceptRingingCall()
            Timber.d("Call accepted successfully")
            true
        } catch (e: Exception) {
            Timber.e(e, "Failed to accept call")
            false
        }
    }

    @SuppressLint("MissingPermission")
    fun rejectCall(context: Context): Boolean {
        return try {
            val telecomManager = context.getSystemService(Context.TELECOM_SERVICE) as TelecomManager
            telecomManager.endCall()
            Timber.d("Call ended/rejected successfully")
            true
        } catch (e: Exception) {
            Timber.e(e, "Failed to end call")
            false
        }
    }
}
