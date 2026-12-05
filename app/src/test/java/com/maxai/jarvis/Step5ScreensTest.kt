package com.maxai.jarvis

import com.maxai.jarvis.ui.BUILTIN_COMMAND_CATEGORIES
import com.maxai.jarvis.ui.COMMAND_FILTER_OPTIONS
import com.maxai.jarvis.ui.filterBuiltinCommands
import com.maxai.jarvis.util.AiAction
import com.maxai.jarvis.util.LastActionRegistry
import com.maxai.jarvis.ui.validateGeminiApiKeyInput
import com.maxai.jarvis.ui.validatePersonalDetails
import com.maxai.jarvis.ui.viewmodel.ModerationDecision
import com.maxai.jarvis.ui.viewmodel.parseModerationVerdict
import com.maxai.jarvis.util.PromptVersion
import com.maxai.jarvis.util.SystemPromptRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Step5ScreensTest {

    @Test
    fun geminiApiKeyValidation_rejectsBlankShortAndWhitespace() {
        assertNotNull(validateGeminiApiKeyInput(""))
        assertNotNull(validateGeminiApiKeyInput("short_key"))
        assertNotNull(validateGeminiApiKeyInput("AIzaSyValidPrefix ButHasSpaces12345"))
        assertNull(validateGeminiApiKeyInput("  AIzaSyDemoValidFormatKeyValue_1234567890  "))
    }

    @Test
    fun personalDetailsValidation_enforcesNameAndOptionalValidEmail() {
        val (blankNameErr, _) = validatePersonalDetails("", "user@example.com")
        assertNotNull(blankNameErr)

        val (validNameErr, badEmailErr) = validatePersonalDetails("Mukul", "not-an-email")
        assertNull(validNameErr)
        assertNotNull(badEmailErr)

        val (okNameErr, emptyEmailErr) = validatePersonalDetails("Mukul", "")
        assertNull(okNameErr)
        assertNull(emptyEmailErr)

        val (ok2, okEmail) = validatePersonalDetails("Mukul", "mukul@example.com")
        assertNull(ok2)
        assertNull(okEmail)
    }

    @Test
    fun commandLibrary_preservesRequiredCategoriesFiltersAndHasUniqueKeys() {
        val categoryNames = BUILTIN_COMMAND_CATEGORIES.map { it.first }
        assertTrue(categoryNames.containsAll(listOf("Messaging", "Media", "System")))

        val keys = BUILTIN_COMMAND_CATEGORIES.flatMap { (category, commands) ->
            commands.map { cmd -> "cmd_${category}_$cmd" }
        }
        assertEquals(keys.size, keys.distinct().size)

        val filtered = filterBuiltinCommands(query = "Spotify", selectedCategory = "All")
        assertEquals(1, filtered.size)
        assertEquals("Media", filtered.first().first)

        // Filter chip labels must not duplicate section header strings used in UI tests
        val reservedUiTestHeaders = listOf("Messaging", "Media", "System")
        for (option in COMMAND_FILTER_OPTIONS) {
            for (header in reservedUiTestHeaders) {
                assertTrue(
                    "Chip '${option.chipLabel}' must not match UI test selector '$header'",
                    !option.chipLabel.contains(header, ignoreCase = true)
                )
            }
        }
    }

    @Test
    fun lastActionRegistry_recordsAndClearsLatestCommandContext() {
        LastActionRegistry.record(
            prompt = "Open Spotify and play Acoustic Focus",
            action = AiAction(
                type = "MEDIA",
                target = "Spotify",
                value = "Acoustic Focus",
                platform = "Spotify",
                message = "Playing Acoustic Focus"
            )
        )
        assertEquals("Open Spotify and play Acoustic Focus", LastActionRegistry.lastPrompt)
        assertEquals("Spotify", LastActionRegistry.lastPlatform)
        assertEquals("Playing Acoustic Focus", LastActionRegistry.lastResponse)

        LastActionRegistry.clear()
        assertEquals("", LastActionRegistry.lastPrompt)
        assertEquals("", LastActionRegistry.lastPlatform)
        assertEquals("", LastActionRegistry.lastResponse)
    }

    @Test
    fun suggestionModerationParser_failsClosedUnlessSafe() {
        assertEquals(ModerationDecision.SAFE, parseModerationVerdict("SAFE"))
        assertEquals(ModerationDecision.SAFE, parseModerationVerdict("safe\nFeature idea looks great."))
        assertEquals(ModerationDecision.BLOCKED, parseModerationVerdict("BLOCKED"))
        assertEquals(ModerationDecision.BLOCKED, parseModerationVerdict("SAFE? No, BLOCKED"))
        assertEquals(ModerationDecision.BLOCKED, parseModerationVerdict(null))
        assertEquals(ModerationDecision.BLOCKED, parseModerationVerdict(""))
        assertEquals(ModerationDecision.BLOCKED, parseModerationVerdict("MAYBE"))
    }

    @Test
    fun promptRegistry_switchesVersionsTracksMetricsAndOptimizesTokens() {
        val registry = SystemPromptRegistry()
        registry.setVersion(PromptVersion.VERSION_A_VERBOSE)
        val verbose = registry.buildPrompt("Persona", "Mem", "Hist", "{}", "Turn on Bluetooth")

        registry.setVersion(PromptVersion.VERSION_B_CONCISE)
        val concise = registry.buildPrompt("Persona", "Mem", "Hist", "{}", "Turn on Bluetooth")

        assertTrue(concise.length < verbose.length)

        registry.updateMetrics(latencyMs = 420L, promptLength = concise.length)
        val metrics = registry.latestMetrics.value
        assertEquals(420L, metrics.lastLatencyMs)
        assertEquals(concise.length / 4, metrics.estimatedTokens)
        assertEquals(PromptVersion.VERSION_B_CONCISE, metrics.promptVersion)
    }
}
