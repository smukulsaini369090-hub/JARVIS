package com.maxai.jarvis.util

import android.content.Context
import android.content.Intent
import android.provider.AlarmClock
import android.provider.CalendarContract
import timber.log.Timber

object TimeManager {

    fun setAlarm(context: Context, time: String, label: String? = null): Boolean {
        return try {
            val parts = time.trim().split(":")
            if (parts.size < 2) return false
            val hour = parts[0].toInt()
            val minute = parts[1].take(2).toInt()
            if (hour !in 0..23 || minute !in 0..59) return false

            val intent = Intent(AlarmClock.ACTION_SET_ALARM).apply {
                putExtra(AlarmClock.EXTRA_HOUR, hour)
                putExtra(AlarmClock.EXTRA_MINUTES, minute)
                putExtra(AlarmClock.EXTRA_MESSAGE, label ?: "Alarm from MAX AI")
                putExtra(AlarmClock.EXTRA_SKIP_UI, true)
            }
            val ok = RestrictedSettingsHelper.safeStartActivity(context, intent, "Clock")
            if (ok) Timber.d("Alarm set for $time with label: $label")
            ok
        } catch (e: Exception) {
            Timber.e(e, "Failed to set alarm")
            false
        }
    }

    fun setTimer(context: Context, seconds: Int, label: String? = null): Boolean {
        val safeSeconds = seconds.coerceAtLeast(1)
        val intent = Intent(AlarmClock.ACTION_SET_TIMER).apply {
            putExtra(AlarmClock.EXTRA_LENGTH, safeSeconds)
            putExtra(AlarmClock.EXTRA_MESSAGE, label ?: "Timer from MAX AI")
            putExtra(AlarmClock.EXTRA_SKIP_UI, false)
        }
        val ok = RestrictedSettingsHelper.safeStartActivity(context, intent, "Clock")
        if (ok) Timber.d("Timer set for $safeSeconds seconds with label: $label")
        return ok
    }

    fun controlStopwatch(context: Context, action: String): Boolean {
        // Android has no standard public stopwatch start/stop intent across OEMs; open Clock cleanly.
        val intent = Intent(AlarmClock.ACTION_SHOW_ALARMS)
        val ok = RestrictedSettingsHelper.safeStartActivity(context, intent, "Clock")
        if (ok) Timber.d("Stopwatch control requested: $action. Opened clock app.")
        return ok
    }

    fun createCalendarEvent(context: Context, title: String, time: String): Boolean {
        val intent = Intent(Intent.ACTION_INSERT).apply {
            data = CalendarContract.Events.CONTENT_URI
            putExtra(CalendarContract.Events.TITLE, title.ifBlank { "Event" })
            putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, System.currentTimeMillis() + 3600000L)
        }
        val ok = RestrictedSettingsHelper.safeStartActivity(context, intent, "Calendar")
        if (ok) Timber.d("Calendar event created: $title")
        return ok
    }
}
