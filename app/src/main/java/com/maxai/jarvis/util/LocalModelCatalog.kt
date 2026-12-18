package com.maxai.jarvis.util

import android.os.Build
import java.net.URI
import java.util.Locale

/**
 * Typed metadata descriptor for an optional, on-demand local LLM artifact.
 * Base APKs never bundle model weights; downloads stay opt-in and fail-closed on SHA-256.
 */
data class LocalModelEntry(
    val id: String,
    val displayName: String,
    val localFileName: String,
    val sizeBytes: Long,
    val minRamMb: Int,
    val minAvailableRamMb: Int = LocalModelCatalog.MIN_RUNTIME_AVAILABLE_RAM_MB,
    val downloadUrl: String,
    val sha256: String,
    val license: String,
    val notes: String,
    val recommended: Boolean = false
) {
    val metaFileName: String
        get() = "${localFileName.substringBeforeLast('.')}.meta"

    val sizeMiB: Long
        get() = sizeBytes / (1024L * 1024L)

    val sha256Short: String
        get() = if (sha256.length >= 12) "${sha256.take(8)}...${sha256.takeLast(4)}" else sha256
}

/**
 * Verified catalog of non-gated, MediaPipe/LiteRT-compatible local LLM artifacts.
 * All URLs, exact byte counts, and 64-hex SHA-256 digests were verified directly against
 * Hugging Face LFS API metadata (`lfs.oid`) and CDN `X-Linked-ETag` / `Content-Length` headers.
 */
object LocalModelCatalog {
    const val MIN_SUPPORTED_SDK = Build.VERSION_CODES.R
    const val MIN_RUNTIME_AVAILABLE_RAM_MB = 400
    const val DEFAULT_MODEL_ID = "smollm_135m_instruct"
    const val LEGACY_GEMMA_MODEL_ID = "gemma_1_1_2b_it"

    private val ALLOWED_EXACT_HOSTS = setOf("huggingface.co", "hf.co")
    private val ALLOWED_HOST_SUFFIXES = setOf(".huggingface.co", ".hf.co")
    private val SAFE_ID_REGEX = Regex("^[a-z0-9_]+$")
    private val SAFE_FILENAME_REGEX = Regex("^[A-Za-z0-9._-]+\\.(bin|task)$")

    val ENTRIES: List<LocalModelEntry> = listOf(
        LocalModelEntry(
            id = DEFAULT_MODEL_ID,
            displayName = "SmolLM 135M Instruct (Compact)",
            localFileName = "smollm_135m_instruct_q8.task",
            sizeBytes = 166_754_726L,
            minRamMb = 512,
            minAvailableRamMb = MIN_RUNTIME_AVAILABLE_RAM_MB,
            downloadUrl = "https://huggingface.co/litert-community/SmolLM-135M-Instruct/resolve/main/SmolLM-135M-Instruct_multi-prefill-seq_q8_ekv1280.task",
            sha256 = "6987dce5ac4f71032b070cf13412a5de0e49c04d271a053fc7d9d59a0dc104e9",
            license = "Apache-2.0 (litert-community)",
            notes = "Smallest download (~159 MiB) for fast offline chat fallback on most Android 11+ phones.",
            recommended = true
        ),
        LocalModelEntry(
            id = LEGACY_GEMMA_MODEL_ID,
            displayName = "Gemma 1.1 2B IT (INT4)",
            localFileName = "gemma_2b_instruct.bin",
            sizeBytes = 1_346_427_328L,
            minRamMb = 4096,
            minAvailableRamMb = MIN_RUNTIME_AVAILABLE_RAM_MB,
            downloadUrl = "https://huggingface.co/innermost47/gemma-2b-it-int4-mediapipe/resolve/main/gemma-1.1-2b-it-cpu-int4.bin",
            sha256 = "ba103a4c9a7d0fc9d71015836e4c2412867db716e411000cc8573e882dce44cd",
            license = "Gemma Terms (ai.google.dev/gemma/terms)",
            notes = "Balanced CPU INT4 model (~1.25 GiB). Retains legacy gemma_2b_instruct.bin compatibility."
        ),
        LocalModelEntry(
            id = "qwen_2_5_1_5b_instruct",
            displayName = "Qwen 2.5 1.5B Instruct (Q8)",
            localFileName = "qwen_2_5_1_5b_instruct_q8.task",
            sizeBytes = 1_597_913_616L,
            minRamMb = 4096,
            minAvailableRamMb = MIN_RUNTIME_AVAILABLE_RAM_MB,
            downloadUrl = "https://huggingface.co/litert-community/Qwen2.5-1.5B-Instruct/resolve/main/Qwen2.5-1.5B-Instruct_multi-prefill-seq_q8_ekv1280.task",
            sha256 = "8d867a7c93a6acf2892f08e0174e2f6f351ad256b7e3cfb6d6cd9c89794b42e0",
            license = "Apache-2.0 (litert-community)",
            notes = "Stronger multilingual/Hinglish reasoning (~1.49 GiB). Best on 6GB+ RAM devices over Wi-Fi."
        )
    )

    fun defaultEntry(): LocalModelEntry = ENTRIES.first()

    fun findById(modelId: String?): LocalModelEntry? {
        if (modelId.isNullOrBlank()) return null
        val clean = modelId.trim()
        return ENTRIES.firstOrNull { it.id.equals(clean, ignoreCase = true) }
    }

    fun isValidSha256Hex(raw: String?): Boolean {
        val trimmed = raw?.trim() ?: return false
        return trimmed.length == 64 && trimmed.all { it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F' }
    }

    /**
     * Strict HTTPS allowlist confining model downloads and every redirect hop to official
     * Hugging Face hosts (`huggingface.co`, `hf.co`, and their direct subdomains).
     */
    fun isAllowedModelUrl(rawUrl: String?): Boolean {
        val trimmed = rawUrl?.trim().orEmpty()
        if (trimmed.isEmpty()) return false
        val uri = runCatching { URI(trimmed) }.getOrNull() ?: return false
        if (!"https".equals(uri.scheme, ignoreCase = true)) return false
        if (uri.userInfo != null) return false
        if (uri.port != -1 && uri.port != 443) return false
        val host = uri.host?.lowercase(Locale.US)?.trimEnd('.') ?: return false
        val hostAllowed = host in ALLOWED_EXACT_HOSTS || ALLOWED_HOST_SUFFIXES.any { host.endsWith(it) }
        if (!hostAllowed) return false
        val path = uri.rawPath.orEmpty()
        return path.isNotEmpty() && !path.contains("..") && !path.contains('\\')
    }

    /**
     * Returns validation errors for a catalog entry; empty list means the entry is safe to serve.
     */
    fun validateEntry(entry: LocalModelEntry): List<String> = buildList {
        if (!SAFE_ID_REGEX.matches(entry.id)) add("Invalid model id: ${entry.id}")
        if (entry.displayName.isBlank()) add("Missing displayName for ${entry.id}")
        if (!SAFE_FILENAME_REGEX.matches(entry.localFileName) || entry.localFileName.contains("..")) {
            add("Unsafe localFileName: ${entry.localFileName}")
        }
        if (entry.sizeBytes <= 0L) add("sizeBytes must be > 0 for ${entry.id}")
        if (entry.minRamMb < 0) add("minRamMb must be >= 0 for ${entry.id}")
        if (entry.minAvailableRamMb < MIN_RUNTIME_AVAILABLE_RAM_MB) {
            add("minAvailableRamMb must be >= $MIN_RUNTIME_AVAILABLE_RAM_MB for ${entry.id}")
        }
        if (!isAllowedModelUrl(entry.downloadUrl)) add("Disallowed downloadUrl: ${entry.downloadUrl}")
        if (!isValidSha256Hex(entry.sha256)) add("Invalid 64-hex SHA-256 for ${entry.id}")
        if (entry.license.isBlank()) add("Missing license for ${entry.id}")
    }

    fun isDeviceEligible(
        sdkInt: Int,
        totalRamMb: Long,
        availableRamMb: Long,
        entry: LocalModelEntry
    ): Boolean {
        if (sdkInt < MIN_SUPPORTED_SDK) return false
        if (totalRamMb < entry.minRamMb.toLong()) return false
        return availableRamMb >= maxOf(MIN_RUNTIME_AVAILABLE_RAM_MB.toLong(), entry.minAvailableRamMb.toLong())
    }
}
