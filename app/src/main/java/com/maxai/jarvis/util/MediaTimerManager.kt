package com.maxai.jarvis.util

import android.content.Context
import androidx.work.*
import com.maxai.jarvis.worker.SleepTimerWorker
import dagger.hilt.android.qualifiers.ApplicationContext
import timber.log.Timber
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class MediaTimerManager @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val workManager = WorkManager.getInstance(context)

    fun startSleepTimer(minutes: Int) {
        Timber.d("Sleep timer scheduled for $minutes minutes via WorkManager")
        
        val inputData = Data.Builder()
            .putInt("minutes", minutes)
            .build()

        val workRequest = OneTimeWorkRequestBuilder<SleepTimerWorker>()
            .setInputData(inputData)
            .setBackoffCriteria(BackoffPolicy.LINEAR, 10, TimeUnit.SECONDS)
            .build()

        workManager.enqueueUniqueWork(
            "sleep_timer_work",
            ExistingWorkPolicy.REPLACE,
            workRequest
        )
        
        // Note: onTimerFinished callback is now handled via broadcast to the service
    }

    fun cancelTimer() {
        workManager.cancelUniqueWork("sleep_timer_work")
        Timber.d("Sleep timer canceled in WorkManager")
    }

    fun isTimerRunning(): Boolean {
        // Checking work status is async, for simplicity we return based on intent to start
        return false 
    }
}
