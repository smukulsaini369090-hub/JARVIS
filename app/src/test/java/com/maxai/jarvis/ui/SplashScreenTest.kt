package com.maxai.jarvis.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SplashScreenTest {

    @Test
    fun `splash style durations match preview choreography`() {
        assertEquals(2500, SplashStyle.GLASS_BLOOM.baseDurationMs)
        assertEquals(2350, SplashStyle.NEURAL_SYNC.baseDurationMs)
        assertEquals(2050, SplashStyle.MINIMAL_KINETIC.baseDurationMs)
    }

    @Test
    fun `segmentProgress clamps cleanly to 0f and 1f`() {
        assertEquals(0f, segmentProgress(100f, 500f, 1000f), 0.0001f)
        assertEquals(0.5f, segmentProgress(1000f, 500f, 1000f), 0.0001f)
        assertEquals(1f, segmentProgress(2000f, 500f, 1000f), 0.0001f)
    }

    @Test
    fun `evalBarFill follows smooth monotonic keyframe curve`() {
        val p0 = evalBarFill(0f)
        val p35 = evalBarFill(0.35f)
        val p75 = evalBarFill(0.75f)
        val p100 = evalBarFill(1f)

        assertEquals(0f, p0, 0.0001f)
        assertEquals(0.42f, p35, 0.0001f)
        assertEquals(0.84f, p75, 0.0001f)
        assertEquals(1f, p100, 0.0001f)
        assertTrue(p0 < p35 && p35 < p75 && p75 < p100)
    }
}
