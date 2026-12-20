package com.maxai.jarvis.util

import timber.log.Timber
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.ConcurrentLinkedQueue

object InstitutionalLogger {
    private const val MAX_BUFFER_SIZE = 100
    private const val REPORT_HEADER = "MAX AI Health Report:\n"
    private const val RECENT_REPORT_HEADER = "MAX AI Health Report (most recent entries):\n"
    private val logBuffer = ConcurrentLinkedQueue<String>()

    fun log(message: String, level: Int = 4) { // 4 is Log.INFO
        val redacted = PiiMaskingEngine.sanitizeDiagnostics(message)
        val formatted = "[${System.currentTimeMillis()}] $redacted"
        Timber.log(level, formatted)

        logBuffer.add(formatted)
        while (logBuffer.size > MAX_BUFFER_SIZE) {
            logBuffer.poll()
        }
    }

    fun error(message: String, throwable: Throwable? = null) {
        val safeMsg = PiiMaskingEngine.sanitizeDiagnostics(message)
        val safeErr = PiiMaskingEngine.sanitizeDiagnostics(throwable?.javaClass?.simpleName ?: "None")
        log("ERROR: $safeMsg | $safeErr", 6)
    }

    fun getHealthReport(): String {
        val report = StringBuilder(REPORT_HEADER)
        logBuffer.forEach { report.append(it).append("\n") }
        return report.toString()
    }

    /**
     * Returns the newest redacted diagnostic lines bounded by [maxChars], always starting
     * on a clean line boundary with a clear header restored.
     */
    fun getRecentHealthReportTail(maxChars: Int = 1500): String {
        val lines = logBuffer.toList()
        if (lines.isEmpty()) return "${REPORT_HEADER}No session events recorded."
        val safeLimit = maxChars.coerceAtLeast(120)
        val selected = ArrayDeque<String>()
        var length = RECENT_REPORT_HEADER.length
        for (idx in lines.indices.reversed()) {
            val line = lines[idx]
            val added = line.length + 1
            if (selected.isNotEmpty() && length + added > safeLimit) break
            selected.addFirst(line)
            length += added
        }
        return buildString {
            append(RECENT_REPORT_HEADER)
            selected.forEach { append(it).append('\n') }
        }.trimEnd()
    }

    fun clear() {
        logBuffer.clear()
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
