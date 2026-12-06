package com.maxai.jarvis

import com.maxai.jarvis.util.ContextEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ContextEngineTest {

    @Test
    fun `resolveProactiveSuggestion prioritizes low battery when unplugged`() {
        val suggestion = ContextEngine.resolveProactiveSuggestion(
            batteryLevel = 14,
            isCharging = false,
            temperatureC = 32f,
            hourOfDay = 14
        )
        assertNotNull(suggestion)
        assertEquals("LOW_BATTERY", suggestion!!.type)
        assertEquals("SYSTEM_CONTROL", suggestion.action?.type)
        assertEquals("brightness", suggestion.action?.target)
    }

    @Test
    fun `resolveProactiveSuggestion skips low battery when charging and checks thermal and night`() {
        val highTemp = ContextEngine.resolveProactiveSuggestion(
            batteryLevel = 10,
            isCharging = true,
            temperatureC = 47.5f,
            hourOfDay = 15
        )
        assertEquals("HIGH_TEMP", highTemp?.type)

        val night = ContextEngine.resolveProactiveSuggestion(
            batteryLevel = 80,
            isCharging = false,
            temperatureC = 30f,
            hourOfDay = 23
        )
        assertEquals("NIGHT_ROUTINE", night?.type)
        assertEquals("07:00", night?.action?.time)

        val healthyDay = ContextEngine.resolveProactiveSuggestion(
            batteryLevel = 85,
            isCharging = false,
            temperatureC = 33f,
            hourOfDay = 11
        )
        assertNull(healthyDay)
        assertTrue(ContextEngine.resolveProactiveSuggestion(-1, false, 30f, 11) == null)
    }
}
