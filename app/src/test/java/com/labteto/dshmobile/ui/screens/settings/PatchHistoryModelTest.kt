package com.labteto.dshmobile.ui.screens.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Pengujian JVM untuk kontrak offline "Yang Baru" (SHU Patch History & Release Notes v1.0).
 */
class PatchHistoryModelTest {

    private fun readBundledAsset(): String {
        val asset = File("src/main/assets/${PatchHistoryParser.ASSET_PATH}")
        assertTrue("Asset patch_history.json harus ada: ${asset.absolutePath}", asset.isFile)
        return asset.readText(Charsets.UTF_8)
    }

    @Test
    fun `asset offline valid dan cocok dengan versi terpasang 0_25_0 (2500)`() {
        val state = PatchHistoryParser.loadFromJson(
            rawJson = readBundledAsset(),
            installedVersionName = "0.25.0",
            installedVersionCode = 2500,
        )
        assertTrue("Harus Loaded, aktual: $state", state is PatchHistoryLoadState.Loaded)
        val loaded = state as PatchHistoryLoadState.Loaded
        assertTrue("Harus punya catatan untuk 0.25.0 (2500)", loaded.currentEntries.isNotEmpty())
        assertTrue(loaded.otherEntries.isEmpty())
        assertEquals("CHANGELOG.md", loaded.sourceOfTruth)
        assertNotNull(loaded.releasesUrl)
        assertTrue(loaded.releasesUrl!!.startsWith("https://github.com/"))
        assertTrue(loaded.currentEntries.all { it.version == "0.25.0" && it.versionCode == 2500 })
    }

    @Test
    fun `catatan versi lain tidak pernah dimasukkan ke versi terpasang`() {
        val sample = """
            {
              "schemaVersion": 1,
              "component": "deepshu-apk",
              "entries": [
                {
                  "id": "v-other",
                  "component": "deepshu-apk",
                  "version": "0.26.0",
                  "versionCode": 2600,
                  "date": "2026-12-27",
                  "status": "QA",
                  "stage": "pushed",
                  "summary": "Versi lebih baru yang belum terpasang."
                },
                {
                  "id": "v-same-name-diff-code",
                  "component": "deepshu-apk",
                  "version": "0.25.0",
                  "versionCode": 2501,
                  "date": "2026-12-26",
                  "status": "QA",
                  "stage": "committed",
                  "summary": "Build berbeda dengan versionCode berbeda."
                },
                {
                  "id": "v-installed",
                  "component": "deepshu-apk",
                  "version": "0.25.0",
                  "versionCode": 2500,
                  "date": "2026-12-26",
                  "status": "PARTIAL",
                  "stage": "tested",
                  "summary": "Build yang benar-benar terpasang."
                }
              ]
            }
        """.trimIndent()
        val loaded = PatchHistoryParser.loadFromJson(sample, "0.25.0", 2500) as PatchHistoryLoadState.Loaded
        assertEquals(listOf("v-installed"), loaded.currentEntries.map { it.id })
        assertEquals(listOf("v-other", "v-same-name-diff-code"), loaded.otherEntries.map { it.id })
    }

    @Test
    fun `keadaan kosong jujur saat versi terpasang tidak memiliki catatan`() {
        val loaded = PatchHistoryParser.loadFromJson(
            rawJson = readBundledAsset(),
            installedVersionName = "0.99.0",
            installedVersionCode = 9900,
        ) as PatchHistoryLoadState.Loaded
        assertTrue("currentEntries harus kosong untuk versi 0.99.0", loaded.currentEntries.isEmpty())
        assertTrue("otherEntries tetap memuat riwayat versi lain", loaded.otherEntries.isNotEmpty())
    }

    @Test
    fun `file hilang atau kosong mengembalikan Missing`() {
        assertEquals(PatchHistoryLoadState.Missing, PatchHistoryParser.loadFromJson(null, "0.25.0", 2500))
        assertEquals(PatchHistoryLoadState.Missing, PatchHistoryParser.loadFromJson("   ", "0.25.0", 2500))
    }

    @Test
    fun `json rusak atau skema tidak didukung atau status ilegal mengembalikan Invalid`() {
        assertTrue(PatchHistoryParser.loadFromJson("{rusak", "0.25.0", 2500) is PatchHistoryLoadState.Invalid)

        val badSchema = """{"schemaVersion": 99, "component": "deepshu-apk", "entries": []}"""
        assertTrue(PatchHistoryParser.loadFromJson(badSchema, "0.25.0", 2500) is PatchHistoryLoadState.Invalid)

        val badStatus = """
            {
              "schemaVersion": 1,
              "component": "deepshu-apk",
              "entries": [{
                "id": "bad",
                "component": "deepshu-apk",
                "version": "0.25.0",
                "date": "2026-12-26",
                "status": "AWESOME",
                "stage": "committed",
                "summary": "Tidak valid."
              }]
            }
        """.trimIndent()
        assertTrue(PatchHistoryParser.loadFromJson(badStatus, "0.25.0", 2500) is PatchHistoryLoadState.Invalid)
    }

    @Test
    fun `sanitasi url menolak skema tidak aman dan parameter token`() {
        assertEquals(
            "https://github.com/tmttimo5ratag/deepshu/releases",
            PatchHistoryParser.sanitizeExternalUrl("https://github.com/tmttimo5ratag/deepshu/releases"),
        )
        assertNull(PatchHistoryParser.sanitizeExternalUrl("http://example.com/releases"))
        assertNull(PatchHistoryParser.sanitizeExternalUrl("https://github.com/x?token=secret"))
        assertNull(PatchHistoryParser.sanitizeExternalUrl("https://user:pass@github.com/x"))
        assertNull(PatchHistoryParser.sanitizeExternalUrl("javascript:alert(1)"))
    }

    @Test
    fun `pemilihan bahasa mengutamakan Indonesia dan fallback summaryEn untuk locale lain`() {
        val entry = PatchHistoryEntry(
            id = "i18n",
            component = "deepshu-apk",
            version = "0.25.0",
            date = "2026-12-26",
            status = "QA",
            stage = "committed",
            summary = "Ringkasan Indonesia",
            summaryEn = "English summary",
        )
        assertEquals("Ringkasan Indonesia", PatchHistoryParser.localizedSummary(entry, "in-ID"))
        assertEquals("Ringkasan Indonesia", PatchHistoryParser.localizedSummary(entry, "id"))
        assertEquals("English summary", PatchHistoryParser.localizedSummary(entry, "en-US"))
        assertFalse(PatchHistoryStatus.STABLE.isWarning)
        assertTrue(PatchHistoryStatus.QA.isWarning)
    }

    @Test
    fun `asset offline tidak mengandung token atau placeholder self-reference`() {
        val raw = readBundledAsset()
        val forbidden = listOf("ghp_", "github_pat_", "AIza", "sk-", "Bearer ", "TODO_SHA256", "SELF_HASH")
        forbidden.forEach { marker ->
            assertFalse("Asset tidak boleh memuat $marker", raw.contains(marker))
        }
        val shaRegex = Regex("^[0-9a-f]{64}$")
        val loaded = PatchHistoryParser.loadFromJson(raw, "0.25.0", 2500) as PatchHistoryLoadState.Loaded
        loaded.currentEntries.flatMap { it.artifacts }.forEach { artifact ->
            if (artifact.sha256.isNotBlank()) {
                assertTrue("Digest tidak valid pada ${artifact.name}: ${artifact.sha256}", shaRegex.matches(artifact.sha256))
            }
        }
    }
}
