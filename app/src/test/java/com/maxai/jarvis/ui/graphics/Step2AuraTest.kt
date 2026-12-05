package com.maxai.jarvis.ui.graphics

import android.os.Build
import android.view.WindowManager
import com.maxai.jarvis.overlay.EdgeGlowOverlayManager
import com.maxai.jarvis.overlay.MaxAiStatus
import com.maxai.jarvis.overlay.ClipboardChip
import com.maxai.jarvis.util.PerformanceTier
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Step 2 unit tests covering:
 * 1. RMS normalization bounds and non-finite guards (`normalizeRms`, `rmsForStatus`)
 * 2. `MaxAiStatus` -> edge-glow visibility mapping (`isAuraVisible`)
 * 3. `resolveAuraRenderMode` across SDK levels, `PerformanceTier`, `reducedMotion`, and `isThrottling`
 * 4. `auraColorsFor` palette determinism and contrast ordering
 * 5. `EdgeGlowOverlayManager.EDGE_GLOW_WINDOW_FLAGS` touch-passthrough safety flags
 */
class Step2AuraTest {

    // -----------------------------------------------------------------------
    // 1. RMS normalization & extraction
    // -----------------------------------------------------------------------

    @Test
    fun `normalizeRms clamps negative input to 0`() {
        assertEquals(0f, normalizeRms(-5f), 0.0001f)
    }

    @Test
    fun `normalizeRms maps 0 to 0`() {
        assertEquals(0f, normalizeRms(0f), 0.0001f)
    }

    @Test
    fun `normalizeRms maps midpoint 5 to 0_5`() {
        assertEquals(0.5f, normalizeRms(5f), 0.0001f)
    }

    @Test
    fun `normalizeRms maps 10 to 1`() {
        assertEquals(1f, normalizeRms(10f), 0.0001f)
    }

    @Test
    fun `normalizeRms clamps above 10 to 1`() {
        assertEquals(1f, normalizeRms(24f), 0.0001f)
    }

    @Test
    fun `normalizeRms guards NaN and Infinites safely`() {
        assertEquals(0f, normalizeRms(Float.NaN), 0.0001f)
        assertEquals(0f, normalizeRms(Float.POSITIVE_INFINITY), 0.0001f)
        assertEquals(0f, normalizeRms(Float.NEGATIVE_INFINITY), 0.0001f)
    }

    @Test
    fun `rmsForStatus extracts live audio levels and returns 0 for non-audio states`() {
        assertEquals(6.2f, rmsForStatus(MaxAiStatus.Listening(6.2f)), 0.0001f)
        assertEquals(3.4f, rmsForStatus(MaxAiStatus.Dictating(3.4f)), 0.0001f)
        assertEquals(1.5f, rmsForStatus(MaxAiStatus.Processing(1.5f)), 0.0001f)
        assertEquals(0f, rmsForStatus(MaxAiStatus.Idle), 0.0001f)
        assertEquals(0f, rmsForStatus(MaxAiStatus.Executing("Done")), 0.0001f)
        assertEquals(0f, rmsForStatus(MaxAiStatus.Error("Err")), 0.0001f)
        assertEquals(0f, rmsForStatus(MaxAiStatus.Proactive("Summarize", "cmd")), 0.0001f)
        assertEquals(0f, rmsForStatus(MaxAiStatus.Clipboard("Copied", listOf(ClipboardChip("Translate", "translate")))), 0.0001f)
        assertEquals(0f, rmsForStatus(MaxAiStatus.ActionHub("Settings")), 0.0001f)
    }

    // -----------------------------------------------------------------------
    // 2. MaxAiStatus -> edge-glow visibility
    // -----------------------------------------------------------------------

    @Test
    fun `isAuraVisible is true only for active voice and response states`() {
        assertTrue(isAuraVisible(MaxAiStatus.Listening(2f)))
        assertTrue(isAuraVisible(MaxAiStatus.Processing()))
        assertTrue(isAuraVisible(MaxAiStatus.Dictating(4f)))
        assertTrue(isAuraVisible(MaxAiStatus.Executing("Searching")))
        assertTrue(isAuraVisible(MaxAiStatus.Error("Mic busy")))

        assertFalse(isAuraVisible(MaxAiStatus.Idle))
        assertFalse(isAuraVisible(MaxAiStatus.Proactive("Summarize", "cmd")))
        assertFalse(isAuraVisible(MaxAiStatus.Clipboard("Copied text", emptyList())))
        assertFalse(isAuraVisible(MaxAiStatus.ActionHub("YouTube")))
    }

    // -----------------------------------------------------------------------
    // 3. Real production resolveAuraRenderMode fallbacks
    // -----------------------------------------------------------------------

    @Test
    fun `resolveAuraRenderMode returns NONE for Idle even on high-end API 35`() {
        assertEquals(
            AuraRenderMode.NONE,
            resolveAuraRenderMode(
                status = MaxAiStatus.Idle,
                reducedMotion = false,
                isThrottling = false,
                performanceTier = PerformanceTier.HIGH_END,
                sdkInt = 35
            )
        )
    }

    @Test
    fun `resolveAuraRenderMode returns NONE when reducedMotion is enabled`() {
        assertEquals(
            AuraRenderMode.NONE,
            resolveAuraRenderMode(
                status = MaxAiStatus.Listening(5f),
                reducedMotion = true,
                isThrottling = false,
                performanceTier = PerformanceTier.HIGH_END,
                sdkInt = 35
            )
        )
    }

    @Test
    fun `resolveAuraRenderMode downgrades to HAIRLINE under thermal throttling`() {
        assertEquals(
            AuraRenderMode.HAIRLINE,
            resolveAuraRenderMode(
                status = MaxAiStatus.Listening(5f),
                reducedMotion = false,
                isThrottling = true,
                performanceTier = PerformanceTier.HIGH_END,
                sdkInt = 35
            )
        )
    }

    @Test
    fun `resolveAuraRenderMode downgrades to HAIRLINE on LOW_END hardware`() {
        assertEquals(
            AuraRenderMode.HAIRLINE,
            resolveAuraRenderMode(
                status = MaxAiStatus.Dictating(5f),
                reducedMotion = false,
                isThrottling = false,
                performanceTier = PerformanceTier.LOW_END,
                sdkInt = 35
            )
        )
    }

    @Test
    fun `resolveAuraRenderMode picks AGSL on API 33 plus for MID_RANGE and HIGH_END`() {
        assertEquals(
            AuraRenderMode.AGSL,
            resolveAuraRenderMode(
                status = MaxAiStatus.Listening(),
                reducedMotion = false,
                isThrottling = false,
                performanceTier = PerformanceTier.HIGH_END,
                sdkInt = 33
            )
        )
        assertEquals(
            AuraRenderMode.AGSL,
            resolveAuraRenderMode(
                status = MaxAiStatus.Processing(),
                reducedMotion = false,
                isThrottling = false,
                performanceTier = PerformanceTier.MID_RANGE,
                sdkInt = 34
            )
        )
    }

    @Test
    fun `resolveAuraRenderMode picks SWEEP fallback on API 29 through 32`() {
        assertEquals(
            AuraRenderMode.SWEEP,
            resolveAuraRenderMode(
                status = MaxAiStatus.Listening(),
                reducedMotion = false,
                isThrottling = false,
                performanceTier = PerformanceTier.HIGH_END,
                sdkInt = 29
            )
        )
        assertEquals(
            AuraRenderMode.SWEEP,
            resolveAuraRenderMode(
                status = MaxAiStatus.Processing(),
                reducedMotion = false,
                isThrottling = false,
                performanceTier = PerformanceTier.MID_RANGE,
                sdkInt = 32
            )
        )
    }

    // -----------------------------------------------------------------------
    // 4. auraColorsFor semantic palette verification
    // -----------------------------------------------------------------------

    @Test
    fun `auraColorsFor differentiates distinct assistant states and stays deterministic`() {
        val listening = auraColorsFor(MaxAiStatus.Listening(1f))
        val listeningHighRms = auraColorsFor(MaxAiStatus.Listening(9f))
        val dictating = auraColorsFor(MaxAiStatus.Dictating())
        val processing = auraColorsFor(MaxAiStatus.Processing())
        val executing = auraColorsFor(MaxAiStatus.Executing("Working"))
        val error = auraColorsFor(MaxAiStatus.Error("err"))
        val idle = auraColorsFor(MaxAiStatus.Idle)

        assertEquals(listening, listeningHighRms)
        assertNotEquals(listening.primary, processing.primary)
        assertNotEquals(dictating.secondary, processing.secondary)
        assertNotEquals(executing.primary, error.primary)
        assertNotEquals(error.primary, listening.primary)
        assertTrue(listening.alpha > idle.alpha)
        assertTrue(executing.alpha > idle.alpha)
    }

    // -----------------------------------------------------------------------
    // 5. WindowManager touch-passthrough safety flags
    // -----------------------------------------------------------------------

    @Test
    fun `EdgeGlowOverlayManager window flags and opacity cap preserve touch passthrough`() {
        val flags = EdgeGlowOverlayManager.EDGE_GLOW_WINDOW_FLAGS
        assertTrue(flags and WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE != 0)
        assertTrue(flags and WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE != 0)
        assertTrue(flags and WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN != 0)
        assertTrue(flags and WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS != 0)

        assertEquals(
            0.8f,
            EdgeGlowOverlayManager.resolveOverlayAlpha(
                windowType = WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                sdkInt = Build.VERSION_CODES.S,
                maxObscuringOpacity = 0.8f
            ),
            0.0001f
        )
        assertEquals(
            1.0f,
            EdgeGlowOverlayManager.resolveOverlayAlpha(
                windowType = WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                sdkInt = Build.VERSION_CODES.S,
                maxObscuringOpacity = 0.8f
            ),
            0.0001f
        )
    }
}
