package com.maxai.jarvis.worker

import android.content.Context
import android.content.Intent
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.maxai.jarvis.util.ServiceUtils
import kotlinx.coroutines.delay
import timber.log.Timber

class SleepTimerWorker(
    context: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(context, workerParams) {

    override suspend fun doWork(): Result {
        val minutes = inputData.getInt("minutes", 0)
        Timber.d("SleepTimerWorker: Starting delay for $minutes minutes")
        
        delay(minutes * 60 * 1000L)
        
        Timber.d("SleepTimerWorker: Time reached. Sending stop signal.")
        val stopIntent = Intent("com.maxai.jarvis.EXECUTE_COMMAND").apply {
            setPackage(applicationContext.packageName)
            putExtra("command", "stop")
        }
        applicationContext.sendBroadcast(stopIntent, ServiceUtils.INTERNAL_COMMAND_PERMISSION)
        
        return Result.success()
    }
}
