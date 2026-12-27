package com.labteto.dshmobile.ui.screens.settings

import com.labteto.dshmobile.BuildConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Pengujian JVM untuk kontrak offline "Yang Baru" dan pembuktian identitas build.
 */
class PatchHistoryModelTest {

    private fun readBundledAsset(): String {
        val asset = File("src/main/assets/${PatchHistoryParser.ASSET_PATH}")
        assertTrue("Asset patch_history.json harus ada: ${asset.absolutePath}", asset.isFile)
        return asset.readText(Charsets.UTF_8)
    }

    private fun activeBuildIdentity(
        distribution: String = BuildConfig.DISTRIBUTION,
        buildId: String = BuildConfig.BUILD_CANDIDATE_ID,
        gitCommit: String = BuildConfig.GIT_COMMIT,
        worktreeState: String = InstalledBuildIdentity.WORKTREE_CLEAN,
    ) = InstalledBuildIdentity(
        versionName = BuildConfig.VERSION_NAME,
        versionCode = BuildConfig.VERSION_CODE,
        distribution = distribution,
        buildId = buildId,
        gitCommit = gitCommit,
        worktreeState = worktreeState,
    )

    @Test
    fun `asset offline cocok tepat satu entri dengan BuildConfig aktif untuk github dan play`() {
        val raw = readBundledAsset()
        for (flavor in listOf("github", "play")) {
            val state = PatchHistoryParser.loadFromJson(
                rawJson = raw,
                installedIdentity = activeBuildIdentity(
                    distribution = flavor,
                    gitCommit = "",
                ),
            )
            assertTrue("Harus Loaded untuk $flavor, aktual: $state", state is PatchHistoryLoadState.Loaded)
            val loaded = state as PatchHistoryLoadState.Loaded
            assertEquals(PatchHistoryIdentityStatus.VERIFIED, loaded.identityStatus)
            assertEquals(
                listOf("deepshu-0.25.0-integrated-f01-f04-patch-history"),
                loaded.currentEntries.map { it.id },
            )
            assertTrue(
                "Entri kandidat 0.25.0 lain harus masuk otherEntries",
                loaded.otherEntries.map { it.id }.containsAll(
                    listOf(
                        "deepshu-0.25.0-patch-history-v1",
                        "deepshu-0.25.0-branding-v1.1-r2-qa",
                        "deepshu-0.25.0-g7-acceptance-cdbbb63a",
                    ),
                ),
            )
            assertEquals("CHANGELOG.md", loaded.sourceOfTruth)
            assertNotNull(loaded.releasesUrl)
            assertTrue(loaded.releasesUrl!!.startsWith("https://github.com/"))
        }
    }

    @Test
    fun `tiga entri dengan versionName dan versionCode sama dibedakan oleh buildId`() {
        val sample = """
            {
              "schemaVersion": 1,
              "component": "deepshu-apk",
              "entries": [
                {
                  "id": "cand-a",
                  "component": "deepshu-apk",
                  "version": "0.25.0",
                  "versionCode": 2500,
                  "buildId": "build-cand-a",
                  "distributions": ["github", "play"],
                  "date": "2026-12-24",
                  "status": "PARTIAL",
                  "stage": "pushed",
                  "summary": "Kandidat A."
                },
                {
                  "id": "cand-b",
                  "component": "deepshu-apk",
                  "version": "0.25.0",
                  "versionCode": 2500,
                  "buildId": "build-cand-b",
                  "distributions": ["github", "play"],
                  "date": "2026-12-26",
                  "status": "QA",
                  "stage": "tested",
                  "summary": "Kandidat B yang benar-benar terpasang."
                },
                {
                  "id": "cand-c",
                  "component": "deepshu-apk",
                  "version": "0.25.0",
                  "versionCode": 2500,
                  "buildId": "build-cand-c",
                  "distributions": ["github"],
                  "date": "2026-12-26",
                  "status": "QA",
                  "stage": "committed",
                  "summary": "Kandidat C."
                }
              ]
            }
        """.trimIndent()

        val loaded = PatchHistoryParser.loadFromJson(
            rawJson = sample,
            installedIdentity = InstalledBuildIdentity(
                versionName = "0.25.0",
                versionCode = 2500,
                distribution = "github",
                buildId = "build-cand-b",
                worktreeState = InstalledBuildIdentity.WORKTREE_CLEAN,
            ),
        ) as PatchHistoryLoadState.Loaded

        assertEquals(PatchHistoryIdentityStatus.VERIFIED, loaded.identityStatus)
        assertEquals(listOf("cand-b"), loaded.currentEntries.map { it.id })
        assertEquals(listOf("cand-a", "cand-c"), loaded.otherEntries.map { it.id })
    }

    @Test
    fun `flavor play tidak pernah mencocokkan entri khusus github`() {
        val raw = readBundledAsset()
        val playMismatch = PatchHistoryParser.loadFromJson(
            rawJson = raw,
            installedIdentity = InstalledBuildIdentity(
                versionName = "0.25.0",
                versionCode = 2500,
                distribution = "play",
                buildId = "deepshu-0.25.0-branding-v1.1-r2-qa",
            ),
        ) as PatchHistoryLoadState.Loaded

        assertEquals(PatchHistoryIdentityStatus.NO_MATCH, playMismatch.identityStatus)
        assertTrue(playMismatch.currentEntries.isEmpty())
        assertEquals(4, playMismatch.otherEntries.size)
    }

    @Test
    fun `identitas build tidak tersedia tidak boleh menebak entri`() {
        val loaded = PatchHistoryParser.loadFromJson(
            rawJson = readBundledAsset(),
            installedIdentity = InstalledBuildIdentity(
                versionName = "0.25.0",
                versionCode = 2500,
                distribution = "github",
                buildId = "",
                gitCommit = "",
            ),
        ) as PatchHistoryLoadState.Loaded

        assertEquals(PatchHistoryIdentityStatus.UNAVAILABLE, loaded.identityStatus)
        assertTrue("currentEntries wajib kosong saat identitas tidak tersedia", loaded.currentEntries.isEmpty())
        assertEquals(4, loaded.otherEntries.size)
    }

    @Test
    fun `identitas build ambigu atau konflik commit ditolak tanpa menebak`() {
        val collidingCatalog = """
            {
              "schemaVersion": 1,
              "component": "deepshu-apk",
              "entries": [
                {
                  "id": "dup-1",
                  "component": "deepshu-apk",
                  "version": "0.25.0",
                  "versionCode": 2500,
                  "buildId": "same-build-id",
                  "distributions": ["github"],
                  "date": "2026-12-26",
                  "status": "QA",
                  "stage": "committed",
                  "summary": "Entri pertama."
                },
                {
                  "id": "dup-2",
                  "component": "deepshu-apk",
                  "version": "0.25.0",
                  "versionCode": 2500,
                  "buildId": "same-build-id",
                  "distributions": ["github"],
                  "date": "2026-12-26",
                  "status": "QA",
                  "stage": "pushed",
                  "summary": "Entri kedua dengan buildId bentrok."
                }
              ]
            }
        """.trimIndent()

        val ambiguous = PatchHistoryParser.loadFromJson(
            rawJson = collidingCatalog,
            installedIdentity = InstalledBuildIdentity(
                versionName = "0.25.0",
                versionCode = 2500,
                distribution = "github",
                buildId = "same-build-id",
            ),
        ) as PatchHistoryLoadState.Loaded
        assertEquals(PatchHistoryIdentityStatus.AMBIGUOUS, ambiguous.identityStatus)
        assertTrue(ambiguous.currentEntries.isEmpty())
        assertEquals(2, ambiguous.otherEntries.size)

        // Konflik commitSha antara biner dan entri historis juga menghasilkan AMBIGUOUS.
        val commitConflict = PatchHistoryParser.loadFromJson(
            rawJson = readBundledAsset(),
            installedIdentity = InstalledBuildIdentity(
                versionName = "0.25.0",
                versionCode = 2500,
                distribution = "github",
                buildId = "deepshu-0.25.0-branding-v1.1-r2-qa",
                gitCommit = "0000000000000000000000000000000000000000",
            ),
        ) as PatchHistoryLoadState.Loaded
        assertEquals(PatchHistoryIdentityStatus.AMBIGUOUS, commitConflict.identityStatus)
        assertTrue(commitConflict.currentEntries.isEmpty())
    }

    @Test
    fun `working tree dirty menandai MODIFIED_WORKTREE secara jujur`() {
        val dirtyState = PatchHistoryParser.loadFromJson(
            rawJson = readBundledAsset(),
            installedIdentity = activeBuildIdentity(
                worktreeState = InstalledBuildIdentity.WORKTREE_DIRTY,
            ),
        ) as PatchHistoryLoadState.Loaded

        assertEquals(PatchHistoryIdentityStatus.MODIFIED_WORKTREE, dirtyState.identityStatus)
        assertEquals(
            listOf("deepshu-0.25.0-integrated-f01-f04-patch-history"),
            dirtyState.currentEntries.map { it.id },
        )
    }

    @Test
    fun `keadaan kosong jujur saat versi atau build terpasang tidak memiliki catatan`() {
        val loaded = PatchHistoryParser.loadFromJson(
            rawJson = readBundledAsset(),
            installedIdentity = InstalledBuildIdentity(
                versionName = "0.99.0",
                versionCode = 9900,
                distribution = "github",
                buildId = "deepshu-0.99.0",
            ),
        ) as PatchHistoryLoadState.Loaded
        assertEquals(PatchHistoryIdentityStatus.NO_MATCH, loaded.identityStatus)
        assertTrue("currentEntries harus kosong untuk versi 0.99.0", loaded.currentEntries.isEmpty())
        assertTrue("otherEntries tetap memuat riwayat build lain", loaded.otherEntries.isNotEmpty())
    }

    @Test
    fun `file hilang atau kosong mengembalikan Missing`() {
        val id = activeBuildIdentity()
        assertEquals(PatchHistoryLoadState.Missing, PatchHistoryParser.loadFromJson(null, id))
        assertEquals(PatchHistoryLoadState.Missing, PatchHistoryParser.loadFromJson("   ", id))
    }

    @Test
    fun `json rusak atau skema tidak didukung atau status ilegal mengembalikan Invalid`() {
        val id = activeBuildIdentity()
        assertTrue(PatchHistoryParser.loadFromJson("{rusak", id) is PatchHistoryLoadState.Invalid)

        val badSchema = """{"schemaVersion": 99, "component": "deepshu-apk", "entries": []}"""
        assertTrue(PatchHistoryParser.loadFromJson(badSchema, id) is PatchHistoryLoadState.Invalid)

        val badComponent = """{"schemaVersion": 1, "component": "other-app", "entries": []}"""
        assertTrue(PatchHistoryParser.loadFromJson(badComponent, id) is PatchHistoryLoadState.Invalid)

        val badStatus = """
            {
              "schemaVersion": 1,
              "component": "deepshu-apk",
              "entries": [{
                "id": "bad",
                "component": "deepshu-apk",
                "version": "0.25.0",
                "versionCode": 2500,
                "buildId": "bad-id",
                "distributions": ["github"],
                "date": "2026-12-26",
                "status": "AWESOME",
                "stage": "committed",
                "summary": "Tidak valid."
              }]
            }
        """.trimIndent()
        assertTrue(PatchHistoryParser.loadFromJson(badStatus, id) is PatchHistoryLoadState.Invalid)

        val prematureStable = """
            {
              "schemaVersion": 1,
              "component": "deepshu-apk",
              "entries": [{
                "id": "premature",
                "component": "deepshu-apk",
                "version": "0.25.0",
                "versionCode": 2500,
                "buildId": "premature-id",
                "distributions": ["github"],
                "date": "2026-12-26",
                "status": "STABLE",
                "stage": "tested",
                "summary": "Tidak boleh STABLE sebelum released."
              }]
            }
        """.trimIndent()
        assertTrue(PatchHistoryParser.loadFromJson(prematureStable, id) is PatchHistoryLoadState.Invalid)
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
        val loaded = PatchHistoryParser.loadFromJson(raw, activeBuildIdentity(gitCommit = "")) as PatchHistoryLoadState.Loaded
        (loaded.currentEntries + loaded.otherEntries).flatMap { it.artifacts }.forEach { artifact ->
            if (artifact.sha256.isNotBlank()) {
                assertTrue("Digest tidak valid pada ${artifact.name}: ${artifact.sha256}", shaRegex.matches(artifact.sha256))
            }
        }
    }
}
