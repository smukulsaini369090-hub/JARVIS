package com.maxai.jarvis

import com.maxai.jarvis.ui.BUILTIN_COMMAND_CATEGORIES
import com.maxai.jarvis.ui.parseCommandCategoriesJson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class Phase3CatalogParityTest {

    @Test
    fun `canonical command_catalog json matches BUILTIN_COMMAND_CATEGORIES and web portal-catalog json`() {
        val androidCandidates = listOf(
            File("src/main/assets/command_catalog.json"),
            File("app/src/main/assets/command_catalog.json")
        )
        val androidCatalogFile = androidCandidates.firstOrNull { it.exists() }
            ?: error("command_catalog.json not found in ${androidCandidates.map { it.path }}")

        val rawAndroidJson = androidCatalogFile.readText(Charsets.UTF_8)
        val parsed = parseCommandCategoriesJson(rawAndroidJson)
        assertNotNull("Expected valid commandCategories array in ${androidCatalogFile.path}", parsed)
        assertEquals(BUILTIN_COMMAND_CATEGORIES, parsed)

        val webCandidates = listOf(
            File("../web/src/data/portal-catalog.json"),
            File("web/src/data/portal-catalog.json")
        )
        val webCatalogFile = webCandidates.firstOrNull { it.exists() }
        if (webCatalogFile != null) {
            val webParsed = parseCommandCategoriesJson(webCatalogFile.readText(Charsets.UTF_8))
            assertEquals("Web portal-catalog.json drifted from Android command_catalog.json", parsed, webParsed)
            assertTrue("Expected OEM guides in web portal catalog", webCatalogFile.readText(Charsets.UTF_8).contains("oemGuides"))
        }
    }
}
