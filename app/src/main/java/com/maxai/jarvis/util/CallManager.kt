package com.maxai.jarvis.util

import android.annotation.SuppressLint
import android.content.Context
import android.telecom.TelecomManager
import timber.log.Timber

object CallManager {

    @SuppressLint("MissingPermission")
    @JvmOverloads
    fun answerCall(context: Context, supportsDirectTelephony: Boolean = true): Boolean {
        if (!supportsDirectTelephony) {
            Timber.i("CallManager.answerCall skipped: direct telephony disabled on this distribution channel")
            return false
        }
        return runCatching {
            val telecomManager = context.getSystemService(Context.TELECOM_SERVICE) as? TelecomManager
                ?: return false
            telecomManager.acceptRingingCall()
            Timber.d("Call accepted successfully")
            true
        }.onFailure { err ->
            if (err is SecurityException) {
                Timber.w(err, "ANSWER_PHONE_CALLS permission unavailable for acceptRingingCall")
            } else {
                Timber.e(err, "Failed to accept call")
            }
        }.getOrDefault(false)
    }

    @SuppressLint("MissingPermission")
    @JvmOverloads
    fun rejectCall(context: Context, supportsDirectTelephony: Boolean = true): Boolean {
        if (!supportsDirectTelephony) {
            Timber.i("CallManager.rejectCall skipped: direct telephony disabled on this distribution channel")
            return false
        }
        return runCatching {
            val telecomManager = context.getSystemService(Context.TELECOM_SERVICE) as? TelecomManager
                ?: return false
            telecomManager.endCall()
            Timber.d("Call ended/rejected successfully")
            true
        }.onFailure { err ->
            if (err is SecurityException) {
                Timber.w(err, "ANSWER_PHONE_CALLS permission unavailable for endCall")
            } else {
                Timber.e(err, "Failed to end call")
            }
        }.getOrDefault(false)
    }
}
