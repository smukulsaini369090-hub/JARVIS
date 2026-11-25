package com.maxai.jarvis.util

import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.GLES20
import timber.log.Timber

enum class GpuTier {
    LOW, HIGH
}

object GpuProfiler {

    private var cachedTier: GpuTier? = null

    /**
     * Detects the GPU Renderer and determines a Performance Tier.
     * This is an expensive operation that requires an EGL context.
     */
    fun getGpuTier(): GpuTier {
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
            GpuTier.LOW
        }
    }

    private fun determineTier(renderer: String): GpuTier {
        val r = renderer.lowercase()
        
        // Known Low-End / Legacy GPUs
        if (r.contains("mali-400") || r.contains("mali-450") || r.contains("adreno (tm) 2") || 
            r.contains("adreno (tm) 30") || r.contains("powervr sgx")) {
            return GpuTier.LOW
        }
        
        // Modern High-End GPUs (Simplified check)
        if (r.contains("adreno (tm) 6") || r.contains("adreno (tm) 7") || 
            r.contains("mali-g") || r.contains("mali-t8") || r.contains("xclipse")) {
            return GpuTier.HIGH
        }

        // Fallback for mid-range or unknown modern devices
        return GpuTier.HIGH 
    }

    private fun getRendererString(): String {
        val display = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
        val version = IntArray(2)
        EGL14.eglInitialize(display, version, 0, version, 1)

        val configAttribs = intArrayOf(
            EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT,
            EGL14.EGL_NONE
        )
        val configs = arrayOfNulls<EGLConfig>(1)
        val numConfigs = IntArray(1)
        EGL14.eglChooseConfig(display, configAttribs, 0, configs, 0, 1, numConfigs, 0)
        val config = configs[0]

        val contextAttribs = intArrayOf(
            EGL14.EGL_CONTEXT_CLIENT_VERSION, 2,
            EGL14.EGL_NONE
        )
        val context = EGL14.eglCreateContext(display, config, EGL14.EGL_NO_CONTEXT, contextAttribs, 0)
        
        val surfaceAttribs = intArrayOf(
            EGL14.EGL_WIDTH, 1,
            EGL14.EGL_HEIGHT, 1,
            EGL14.EGL_NONE
        )
        val surface = EGL14.eglCreatePbufferSurface(display, config, surfaceAttribs, 0)

        EGL14.eglMakeCurrent(display, surface, surface, context)
        val renderer = GLES20.glGetString(GLES20.GL_RENDERER) ?: "Unknown"
        
        EGL14.eglMakeCurrent(display, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
        EGL14.eglDestroySurface(display, surface)
        EGL14.eglDestroyContext(display, context)
        EGL14.eglTerminate(display)

        return renderer
    }
}
