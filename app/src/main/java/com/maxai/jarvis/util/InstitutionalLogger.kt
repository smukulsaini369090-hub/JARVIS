package com.maxai.jarvis.util

import timber.log.Timber
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.ConcurrentLinkedQueue

object InstitutionalLogger {
    private const val MAX_BUFFER_SIZE = 100
    private val logBuffer = ConcurrentLinkedQueue<String>()

    fun log(message: String, level: Int = 4) { // 4 is Log.INFO
        val redacted = PiiMaskingEngine.sanitize(message)
        val formatted = "[${System.currentTimeMillis()}] $redacted"
        Timber.log(level, formatted)

        logBuffer.add(formatted)
        while (logBuffer.size > MAX_BUFFER_SIZE) {
            logBuffer.poll()
        }
    }

    fun error(message: String, throwable: Throwable? = null) {
        val safeMsg = PiiMaskingEngine.sanitize(message)
        val safeErr = PiiMaskingEngine.sanitize(throwable?.javaClass?.simpleName ?: "None")
        log("ERROR: $safeMsg | $safeErr", 6)
    }

    fun getHealthReport(): String {
        val report = StringBuilder("MAX AI Health Report:\n")
        logBuffer.forEach { report.append(it).append("\n") }
        return report.toString()
    }

    fun dumpLogsToFile(cacheDir: File) {
        val file = File(cacheDir, "maxai_crash_dump.txt")
        runCatching {
            FileOutputStream(file).use { out ->
                out.write(getHealthReport().toByteArray(Charsets.UTF_8))
            }
            Timber.i("Logs dumped safely")
        }.onFailure {
            Timber.e(it, "Failed to dump logs")
        }
    }
}
