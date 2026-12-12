package com.maxai.jarvis.util

import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.EGLContext
import android.opengl.EGLDisplay
import android.opengl.EGLSurface
import android.opengl.GLES20
import timber.log.Timber

enum class GpuTier {
    LOW, HIGH
}

object GpuProfiler {

    @Volatile
    private var cachedTier: GpuTier? = null
    private val eglLock = Any()

    /**
     * Returns whether GPU renderer probing has completed without blocking.
     */
    fun isInitialized(): Boolean = cachedTier != null

    /**
     * Returns the already-probed GPU tier immediately without acquiring the EGL probe lock,
     * preventing main-thread stalls during cold launch while IO warmup initializes EGL.
     */
    fun peekGpuTier(): GpuTier? = cachedTier

    /**
     * Detects the GPU Renderer and determines a Performance Tier safely, caching the result
     * once warmed in background startup so Compose readers avoid main-thread EGL initialization.
     */
    fun getGpuTier(): GpuTier {
        cachedTier?.let { return it }
        synchronized(eglLock) {
            cachedTier?.let { return it }
            return try {
                val renderer = getRendererString()
                Timber.i("MAX AI: GPU Renderer detected: $renderer")
                val tier = determineTier(renderer)
                Timber.i("MAX AI: Assigned GPU Tier: $tier")
                cachedTier = tier
                tier
            } catch (e: Exception) {
                Timber.e(e, "MAX AI: Failed to detect GPU Tier, defaulting to LOW")
                cachedTier = GpuTier.LOW
                GpuTier.LOW
            }
        }
    }

    internal fun determineTier(renderer: String): GpuTier {
        val r = renderer.lowercase()

        if (r.contains("mali-400") || r.contains("mali-450") || r.contains("adreno (tm) 2") ||
            r.contains("adreno (tm) 30") || r.contains("powervr sgx")
        ) {
            return GpuTier.LOW
        }

        if (r.contains("adreno (tm) 6") || r.contains("adreno (tm) 7") ||
            r.contains("adreno (tm) 8") || r.contains("mali-g") ||
            r.contains("mali-t8") || r.contains("xclipse") || r.contains("immortalis")
        ) {
            return GpuTier.HIGH
        }

        return GpuTier.HIGH
    }

    private fun getRendererString(): String {
        val display: EGLDisplay = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
        check(display !== EGL14.EGL_NO_DISPLAY) { "EGL_NO_DISPLAY" }

        val version = IntArray(2)
        check(EGL14.eglInitialize(display, version, 0, version, 1)) { "eglInitialize failed" }

        var context: EGLContext = EGL14.EGL_NO_CONTEXT
        var surface: EGLSurface = EGL14.EGL_NO_SURFACE
        try {
            val configAttribs = intArrayOf(
                EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT,
                EGL14.EGL_NONE
            )
            val configs = arrayOfNulls<EGLConfig>(1)
            val numConfigs = IntArray(1)
            val chooseOk = EGL14.eglChooseConfig(display, configAttribs, 0, configs, 0, 1, numConfigs, 0)
            val chosenConfig = if (chooseOk && numConfigs[0] > 0) configs[0] else null
            val config = checkNotNull(chosenConfig) { "No valid EGLConfig found" }
            val contextAttribs = intArrayOf(
                EGL14.EGL_CONTEXT_CLIENT_VERSION, 2,
                EGL14.EGL_NONE
            )
            context = EGL14.eglCreateContext(display, config, EGL14.EGL_NO_CONTEXT, contextAttribs, 0)
            check(context !== EGL14.EGL_NO_CONTEXT) { "eglCreateContext failed" }

            val surfaceAttribs = intArrayOf(
                EGL14.EGL_WIDTH, 1,
                EGL14.EGL_HEIGHT, 1,
                EGL14.EGL_NONE
            )
            surface = EGL14.eglCreatePbufferSurface(display, config, surfaceAttribs, 0)
            check(surface !== EGL14.EGL_NO_SURFACE) { "eglCreatePbufferSurface failed" }

            check(EGL14.eglMakeCurrent(display, surface, surface, context)) { "eglMakeCurrent failed" }
            return GLES20.glGetString(GLES20.GL_RENDERER) ?: "Unknown"
        } finally {
            runCatching { EGL14.eglMakeCurrent(display, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT) }
            if (surface !== EGL14.EGL_NO_SURFACE) runCatching { EGL14.eglDestroySurface(display, surface) }
            if (context !== EGL14.EGL_NO_CONTEXT) runCatching { EGL14.eglDestroyContext(display, context) }
            runCatching { EGL14.eglTerminate(display) }
        }
    }
}
