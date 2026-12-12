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

    @Volatile
    private var expectedEndEpochMs: Long = 0L

    fun startSleepTimer(minutes: Int) {
        Timber.d("Sleep timer scheduled for $minutes minutes via WorkManager")
        val clampedMinutes = minutes.coerceAtLeast(1)
        expectedEndEpochMs = System.currentTimeMillis() + TimeUnit.MINUTES.toMillis(clampedMinutes.toLong())

        val inputData = Data.Builder()
            .putInt("minutes", clampedMinutes)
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
    }

    fun cancelTimer() {
        expectedEndEpochMs = 0L
        workManager.cancelUniqueWork("sleep_timer_work")
        Timber.d("Sleep timer canceled in WorkManager")
    }

    fun isTimerRunning(): Boolean {
        val activeLocal = expectedEndEpochMs > System.currentTimeMillis()
        if (!activeLocal) return false
        return runCatching {
            workManager.getWorkInfosForUniqueWork("sleep_timer_work")
                .get(1, TimeUnit.SECONDS)
                .any {
                    it.state == WorkInfo.State.ENQUEUED ||
                        it.state == WorkInfo.State.RUNNING ||
                        it.state == WorkInfo.State.BLOCKED
                }
        }.getOrDefault(activeLocal)
    }
}
