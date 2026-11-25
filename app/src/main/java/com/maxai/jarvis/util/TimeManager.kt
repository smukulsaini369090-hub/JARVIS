package com.maxai.jarvis.util

import android.content.Context
import android.content.Intent
import android.provider.AlarmClock
import android.provider.CalendarContract
import timber.log.Timber
import java.util.*

object TimeManager {

    fun setAlarm(context: Context, time: String, label: String? = null) {
        try {
            val parts = time.split(":")
            val hour = parts[0].toInt()
            val minute = parts[1].toInt()

            val intent = Intent(AlarmClock.ACTION_SET_ALARM).apply {
                putExtra(AlarmClock.EXTRA_HOUR, hour)
                putExtra(AlarmClock.EXTRA_MINUTES, minute)
                putExtra(AlarmClock.EXTRA_MESSAGE, label ?: "Alarm from MAX AI")
                putExtra(AlarmClock.EXTRA_SKIP_UI, true)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            Timber.d("Alarm set for $time with label: $label")
        } catch (e: Exception) {
            Timber.e(e, "Failed to set alarm")
        }
    }

    fun setTimer(context: Context, seconds: Int, label: String? = null) {
        try {
            val intent = Intent(AlarmClock.ACTION_SET_TIMER).apply {
                putExtra(AlarmClock.EXTRA_LENGTH, seconds)
                putExtra(AlarmClock.EXTRA_MESSAGE, label ?: "Timer from MAX AI")
                putExtra(AlarmClock.EXTRA_SKIP_UI, false)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            Timber.d("Timer set for $seconds seconds with label: $label")
        } catch (e: Exception) {
            Timber.e(e, "Failed to set timer")
        }
    }

    fun controlStopwatch(context: Context, action: String) {
        try {
            // Android doesn't have a standard public intent to start/stop stopwatch directly across all OEMs,
            // but we can at least open the Clock app to the stopwatch tab if supported, or just open Clock.
            val intent = Intent(AlarmClock.ACTION_SHOW_ALARMS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            // Some devices support specific extras or actions for stopwatch, but they are not standard.
            // For now, we will inform the user and open the Clock app.
            context.startActivity(intent)
            Timber.d("Stopwatch control requested: $action. Opened clock app.")
        } catch (e: Exception) {
            Timber.e(e, "Failed to open clock for stopwatch")
        }
    }

    fun createCalendarEvent(context: Context, title: String, time: String) {
        // Simple implementation using Intent
        try {
            val intent = Intent(Intent.ACTION_INSERT).apply {
                data = CalendarContract.Events.CONTENT_URI
                putExtra(CalendarContract.Events.TITLE, title)
                // In a real app, we'd parse the time properly into a Calendar object
                putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, System.currentTimeMillis() + 3600000) // Default: 1 hour from now
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            Timber.d("Calendar event created: $title")
        } catch (e: Exception) {
            Timber.e(e, "Failed to create calendar event")
        }
    }
}
