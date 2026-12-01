package com.example

import com.example.data.LessonCatalog
import com.example.data.remote.CatalogJson
import com.example.data.remote.CatalogResponse
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * The bundled Kotlin catalog is the source of truth; backend/seed/catalog.json is generated
 * from it and loaded by the backend on startup.
 *
 * Regenerate after editing LessonCatalog:  set CATALOG_EXPORT=1 and run this test.
 */
class CatalogSeedTest {

    private val bundled = CatalogResponse(
        lessons = LessonCatalog.initialLessons,
        voices = LessonCatalog.initialVoiceProfiles,
        phrases = LessonCatalog.initialPocketPhraseCards
    )

    // Gradle runs unit tests with the module directory (app/) as working dir.
    private val seedFile = File("../backend/seed/catalog.json")

    private fun export(): String = CatalogJson.catalogAdapter.indent("  ").toJson(bundled) + "\n"

    @Test
    fun `catalog survives a JSON round trip unchanged`() {
        val decoded = CatalogJson.catalogAdapter.fromJson(export())
        assertEquals(bundled, decoded)
    }

    @Test
    fun `catalog JSON carries stable image keys, not build-specific resource ids`() {
        val json = export()
        assertTrue(json.contains("\"imageKey\""))
        assertTrue(!json.contains("\"imageRes\""))
    }

    @Test
    fun `backend seed file matches the bundled catalog`() {
        val expected = export()
        if (System.getenv("CATALOG_EXPORT") == "1") {
            seedFile.parentFile?.mkdirs()
            seedFile.writeText(expected)
        }
        assertTrue("Missing ${seedFile.path}; run with CATALOG_EXPORT=1", seedFile.exists())
        assertEquals(
            "backend/seed/catalog.json is stale; run CatalogSeedTest with CATALOG_EXPORT=1",
            expected,
            seedFile.readText().replace("\r\n", "\n")
        )
    }
}
