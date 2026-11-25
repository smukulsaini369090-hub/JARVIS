package com.maxai.jarvis.util

import android.content.Context
import android.util.Log
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.RandomAccessFile
import java.util.concurrent.atomic.AtomicLong

object ModelDownloader {
    private const val GEMMA_URL = "https://huggingface.co/innermost47/gemma-2b-it-int4-mediapipe/resolve/main/gemma-1.1-2b-it-cpu-int4.bin"
    
    enum class ModelType { GEMMA }

    private val client = OkHttpClient.Builder()
        .dispatcher(okhttp3.Dispatcher().apply {
            maxRequests = 64
            maxRequestsPerHost = 16
        })
        .build()

    private val _downloadProgress = MutableStateFlow(0f)
    val downloadProgress: StateFlow<Float> = _downloadProgress.asStateFlow()

    private val _isDownloading = MutableStateFlow(false)
    val isDownloading: StateFlow<Boolean> = _isDownloading.asStateFlow()

    private var currentJob: Job? = null
    private val scope = CoroutineScope(Dispatchers.Main + SupervisorJob())

    private const val NUM_CHUNKS = 16 

    fun getModelFile(context: Context, type: ModelType = ModelType.GEMMA): File {
        return when (type) {
            ModelType.GEMMA -> File(context.filesDir, "gemma_2b_instruct.bin")
        }
    }

    fun getMetaFile(context: Context, type: ModelType = ModelType.GEMMA): File {
        return when (type) {
            ModelType.GEMMA -> File(context.filesDir, "gemma_2b_instruct.meta")
        }
    }

    fun isModelDownloaded(context: Context, type: ModelType): Boolean {
        val file = getModelFile(context, type)
        val meta = getMetaFile(context, type)
        return when (type) {
            ModelType.GEMMA -> file.exists() && !meta.exists() && file.length() > 500 * 1024 * 1024
        }
    }

    fun startDownload(context: Context, type: ModelType = ModelType.GEMMA, onComplete: (Boolean) -> Unit) {
        if (_isDownloading.value) return
        currentJob = scope.launch {
            downloadModelInternal(context, type, onComplete)
        }
    }

    fun stopDownload() {
        currentJob?.cancel()
        _isDownloading.value = false
    }

    private suspend fun downloadModelInternal(context: Context, type: ModelType, onComplete: (Boolean) -> Unit) {
        _isDownloading.value = true
        _downloadProgress.value = 0f
        val url = when (type) {
            ModelType.GEMMA -> GEMMA_URL
        }

        withContext(Dispatchers.IO) {
            try {
                var totalSize = 0L
                val headRequest = Request.Builder().url(url).head().build()
                client.newCall(headRequest).execute().use { response ->
                    if (response.isSuccessful) {
                        totalSize = response.header("Content-Length")?.toLong() ?: 0L
                    }
                }

                if (totalSize <= 0) {
                    val getRequest = Request.Builder().url(url).addHeader("Range", "bytes=0-0").build()
                    client.newCall(getRequest).execute().use { response ->
                        val contentRange = response.header("Content-Range")
                        totalSize = contentRange?.substringAfterLast("/")?.toLong() ?: 0L
                    }
                }

                if (totalSize <= 0) throw Exception("Could not determine size")

                val destinationFile = getModelFile(context, type)
                val metaFile = getMetaFile(context, type)
                val chunkProgress = LongArray(NUM_CHUNKS) { 0L }
                var resumedBytes = 0L
                
                if (metaFile.exists()) {
                    try {
                        val lines = metaFile.readLines()
                        if (lines.size == NUM_CHUNKS + 1 && lines[0].toLong() == totalSize) {
                            for (i in 0 until NUM_CHUNKS) {
                                chunkProgress[i] = lines[i+1].toLong()
                                resumedBytes += chunkProgress[i]
                            }
                        }
                    } catch (_: Exception) {}
                }

                if (!destinationFile.exists() || destinationFile.length() != totalSize) {
                    RandomAccessFile(destinationFile, "rw").use { raf -> raf.setLength(totalSize) }
                }

                val chunkSize = totalSize / NUM_CHUNKS
                val bytesDownloadedAccumulator = AtomicLong(resumedBytes)
                
                val jobs = (0 until NUM_CHUNKS).map { i ->
                    val start = i * chunkSize + chunkProgress[i]
                    val end = if (i == NUM_CHUNKS - 1) totalSize - 1 else (i + 1) * chunkSize - 1
                    async {
                        if (start <= end) {
                            downloadChunk(url, destinationFile, metaFile, i, start, end, totalSize, bytesDownloadedAccumulator)
                        }
                    }
                }
                jobs.awaitAll()

                _isDownloading.value = false
                metaFile.delete()
                withContext(Dispatchers.Main) { onComplete(true) }
            } catch (e: Exception) {
                _isDownloading.value = false
                withContext(Dispatchers.Main) { onComplete(false) }
            }
        }
    }

    private suspend fun downloadChunk(url: String, file: File, metaFile: File, chunkIndex: Int, start: Long, end: Long, totalSize: Long, accumulator: AtomicLong) {
        var currentStart = start
        val request = Request.Builder().url(url).addHeader("Range", "bytes=$currentStart-$end").build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw Exception("HTTP ${response.code}")
            val body = response.body ?: throw Exception("Empty body")
            RandomAccessFile(file, "rw").use { raf ->
                raf.seek(currentStart)
                val bis = body.byteStream()
                val buffer = ByteArray(65536)
                var read: Int
                while (bis.read(buffer).also { read = it } != -1) {
                    raf.write(buffer, 0, read)
                    currentStart += read
                    val currentTotal = accumulator.addAndGet(read.toLong())
                    _downloadProgress.value = currentTotal.toFloat() / totalSize.toFloat()
                    if (currentTotal % (10 * 1024 * 1024) < 65536) {
                        saveMeta(metaFile, totalSize, chunkIndex, currentStart - (chunkIndex * (totalSize / NUM_CHUNKS)))
                    }
                }
                saveMeta(metaFile, totalSize, chunkIndex, currentStart - (chunkIndex * (totalSize / NUM_CHUNKS)))
            }
        }
    }

    private val metaMutex = Mutex()
    private suspend fun saveMeta(metaFile: File, totalSize: Long, chunkIndex: Int, downloaded: Long) {
        metaMutex.withLock {
            val progress = LongArray(NUM_CHUNKS) { 0L }
            if (metaFile.exists()) {
                val lines = metaFile.readLines()
                if (lines.size == NUM_CHUNKS + 1) {
                    for (i in 0 until NUM_CHUNKS) progress[i] = lines[i+1].toLong()
                }
            }
            progress[chunkIndex] = downloaded
            val out = StringBuilder().append(totalSize).append("\n")
            for (p in progress) out.append(p).append("\n")
            metaFile.writeText(out.toString())
        }
    }
}
