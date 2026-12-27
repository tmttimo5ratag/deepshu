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
        applicationId: String = "com.deepshu.mobile.qa",
    ) = InstalledBuildIdentity(
        versionName = BuildConfig.VERSION_NAME,
        versionCode = BuildConfig.VERSION_CODE,
        distribution = distribution,
        buildId = buildId,
        gitCommit = gitCommit,
        worktreeState = worktreeState,
        applicationId = applicationId,
    )

    @Test
    fun `asset offline cocok unik dengan buildId aktif sebagai CANDIDATE_UNVERIFIED sebelum commitSha dikunci dan VERIFIED bila commitSha cocok`() {
        val raw = readBundledAsset()
        for (flavor in listOf("github", "play")) {
            val unpinnedCandidate = PatchHistoryParser.loadFromJson(
                rawJson = raw,
                installedIdentity = activeBuildIdentity(
                    distribution = flavor,
                    gitCommit = "0123456789abcdef0123456789abcdef01234567",
                    worktreeState = InstalledBuildIdentity.WORKTREE_CLEAN,
                    applicationId = "com.deepshu.mobile.qa",
                ),
            ) as PatchHistoryLoadState.Loaded
            assertEquals(PatchHistoryIdentityStatus.CANDIDATE_UNVERIFIED, unpinnedCandidate.identityStatus)
            assertEquals(
                listOf("deepshu-0.25.0-qa-sidebyside-20261227"),
                unpinnedCandidate.currentEntries.map { it.id },
            )
            val current = unpinnedCandidate.currentEntries.single()
            assertFalse(
                "Entri QA aktif tidak boleh mengklaim tampilan launcher sudah lolos tanpa bukti fisik",
                current.impact.contains("tampil utuh di launcher", ignoreCase = true),
            )
            assertTrue(
                "Entri kandidat 0.25.0 lain harus masuk otherEntries",
                unpinnedCandidate.otherEntries.map { it.id }.containsAll(
                    listOf(
                        "deepshu-0.25.0-qa-fixes-icon-privacy-buildid",
                        "deepshu-0.25.0-integrated-f01-f04-patch-history",
                        "deepshu-0.25.0-patch-history-v1",
                        "deepshu-0.25.0-branding-v1.1-r2-qa",
                        "deepshu-0.25.0-g7-acceptance-cdbbb63a",
                    ),
                ),
            )
            assertEquals("CHANGELOG.md", unpinnedCandidate.sourceOfTruth)
            assertNotNull(unpinnedCandidate.releasesUrl)
            assertTrue(unpinnedCandidate.releasesUrl!!.startsWith("https://github.com/"))

            // Legacy APK package IDs (com.deepshu.mobile / .debug) must NOT match QA-only entry.
            for (legacyPkg in listOf("com.deepshu.mobile", "com.deepshu.mobile.debug", "")) {
                val legacyAttempt = PatchHistoryParser.loadFromJson(
                    rawJson = raw,
                    installedIdentity = activeBuildIdentity(
                        distribution = flavor,
                        gitCommit = "0123456789abcdef0123456789abcdef01234567",
                        worktreeState = InstalledBuildIdentity.WORKTREE_CLEAN,
                        applicationId = legacyPkg,
                    ),
                ) as PatchHistoryLoadState.Loaded
                assertEquals(PatchHistoryIdentityStatus.NO_MATCH, legacyAttempt.identityStatus)
                assertTrue(legacyAttempt.currentEntries.isEmpty())
            }

            val pinnedVerified = PatchHistoryParser.loadFromJson(
                rawJson = raw,
                installedIdentity = activeBuildIdentity(
                    distribution = flavor,
                    buildId = "deepshu-0.25.0-qa-fixes-icon-privacy-buildid",
                    gitCommit = "52a76f0ae1c55af25b5ce6a78da5dad84c41ca03",
                    worktreeState = InstalledBuildIdentity.WORKTREE_CLEAN,
                    applicationId = "com.deepshu.mobile.debug",
                ),
            ) as PatchHistoryLoadState.Loaded
            assertEquals(PatchHistoryIdentityStatus.VERIFIED, pinnedVerified.identityStatus)
            assertEquals(
                listOf("deepshu-0.25.0-qa-fixes-icon-privacy-buildid"),
                pinnedVerified.currentEntries.map { it.id },
            )
        }
    }

    @Test
    fun `jalur temuan Luna tidak pernah mempromosikan VERIFIED bila metadata commit tidak lengkap atau worktree unknown`() {
        val sampleWithAndWithoutCommit = """
            {
              "schemaVersion": 1,
              "component": "deepshu-apk",
              "entries": [
                {
                  "id": "cand-unpinned",
                  "component": "deepshu-apk",
                  "version": "0.25.0",
                  "versionCode": 2500,
                  "buildId": "build-unpinned",
                  "distributions": ["github", "play"],
                  "commitSha": "",
                  "date": "2026-12-27",
                  "status": "QA",
                  "stage": "pushed",
                  "summary": "Kandidat tanpa commitSha."
                },
                {
                  "id": "cand-pinned",
                  "component": "deepshu-apk",
                  "version": "0.25.0",
                  "versionCode": 2500,
                  "buildId": "build-pinned",
                  "distributions": ["github", "play"],
                  "commitSha": "abcdef0123456789abcdef0123456789abcdef01",
                  "date": "2026-12-26",
                  "status": "QA",
                  "stage": "tested",
                  "summary": "Kandidat dengan commitSha terpin."
                },
                {
                  "id": "cand-other",
                  "component": "deepshu-apk",
                  "version": "0.25.0",
                  "versionCode": 2500,
                  "buildId": "build-other",
                  "distributions": ["github"],
                  "date": "2026-12-24",
                  "status": "PARTIAL",
                  "stage": "pushed",
                  "summary": "Kandidat ketiga."
                }
              ]
            }
        """.trimIndent()

        // 1. commitSha kosong + buildId cocok + GIT_COMMIT kosong + worktree clean -> TIDAK VERIFIED
        val noGitCommit = PatchHistoryParser.loadFromJson(
            sampleWithAndWithoutCommit,
            InstalledBuildIdentity("0.25.0", 2500, "github", "build-unpinned", "", InstalledBuildIdentity.WORKTREE_CLEAN),
        ) as PatchHistoryLoadState.Loaded
        assertEquals(PatchHistoryIdentityStatus.CANDIDATE_UNVERIFIED, noGitCommit.identityStatus)
        assertEquals(listOf("cand-unpinned"), noGitCommit.currentEntries.map { it.id })
        assertEquals(listOf("cand-pinned", "cand-other"), noGitCommit.otherEntries.map { it.id })

        // 2. commitSha kosong + buildId cocok + GIT_COMMIT ada + worktree unknown -> TIDAK VERIFIED
        val unknownWorktree = PatchHistoryParser.loadFromJson(
            sampleWithAndWithoutCommit,
            InstalledBuildIdentity("0.25.0", 2500, "play", "build-unpinned", "abcdef0123456789abcdef0123456789abcdef01", InstalledBuildIdentity.WORKTREE_UNKNOWN),
        ) as PatchHistoryLoadState.Loaded
        assertEquals(PatchHistoryIdentityStatus.CANDIDATE_UNVERIFIED, unknownWorktree.identityStatus)

        // 3. commitSha kosong + buildId cocok + GIT_COMMIT ada + worktree clean -> tetap CANDIDATE_UNVERIFIED
        val unpinnedClean = PatchHistoryParser.loadFromJson(
            sampleWithAndWithoutCommit,
            InstalledBuildIdentity("0.25.0", 2500, "github", "build-unpinned", "abcdef0123456789abcdef0123456789abcdef01", InstalledBuildIdentity.WORKTREE_CLEAN),
        ) as PatchHistoryLoadState.Loaded
        assertEquals(PatchHistoryIdentityStatus.CANDIDATE_UNVERIFIED, unpinnedClean.identityStatus)

        // 4. commitSha terpin + GIT_COMMIT kosong -> TIDAK VERIFIED (CANDIDATE_UNVERIFIED)
        val pinnedMissingBinaryGit = PatchHistoryParser.loadFromJson(
            sampleWithAndWithoutCommit,
            InstalledBuildIdentity("0.25.0", 2500, "github", "build-pinned", "", InstalledBuildIdentity.WORKTREE_CLEAN),
        ) as PatchHistoryLoadState.Loaded
        assertEquals(PatchHistoryIdentityStatus.CANDIDATE_UNVERIFIED, pinnedMissingBinaryGit.identityStatus)

        // 5. commitSha terpin + GIT_COMMIT berbeda -> AMBIGUOUS dan currentEntries kosong
        val pinnedDifferentCommit = PatchHistoryParser.loadFromJson(
            sampleWithAndWithoutCommit,
            InstalledBuildIdentity("0.25.0", 2500, "github", "build-pinned", "9999999999999999999999999999999999999999", InstalledBuildIdentity.WORKTREE_CLEAN),
        ) as PatchHistoryLoadState.Loaded
        assertEquals(PatchHistoryIdentityStatus.AMBIGUOUS, pinnedDifferentCommit.identityStatus)
        assertTrue(pinnedDifferentCommit.currentEntries.isEmpty())

        // 6. commitSha terpin + GIT_COMMIT cocok + worktree dirty -> MODIFIED_WORKTREE
        val pinnedDirty = PatchHistoryParser.loadFromJson(
            sampleWithAndWithoutCommit,
            InstalledBuildIdentity("0.25.0", 2500, "github", "build-pinned", "abcdef0123456789abcdef0123456789abcdef01", InstalledBuildIdentity.WORKTREE_DIRTY),
        ) as PatchHistoryLoadState.Loaded
        assertEquals(PatchHistoryIdentityStatus.MODIFIED_WORKTREE, pinnedDirty.identityStatus)

        // 7. Hanya commitSha cocok + GIT_COMMIT cocok + worktree clean -> VERIFIED
        val fullVerified = PatchHistoryParser.loadFromJson(
            sampleWithAndWithoutCommit,
            InstalledBuildIdentity("0.25.0", 2500, "github", "build-pinned", "abcdef0123456789abcdef0123456789abcdef01", InstalledBuildIdentity.WORKTREE_CLEAN),
        ) as PatchHistoryLoadState.Loaded
        assertEquals(PatchHistoryIdentityStatus.VERIFIED, fullVerified.identityStatus)
        assertEquals(listOf("cand-pinned"), fullVerified.currentEntries.map { it.id })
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
        assertEquals(6, playMismatch.otherEntries.size)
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
        assertEquals(6, loaded.otherEntries.size)

        // Bahkan jika gitCommit ada namun buildId kosong (env tanpa BUILD_CANDIDATE_ID) -> tetap UNAVAILABLE
        val gitOnlyNoBuildId = PatchHistoryParser.loadFromJson(
            rawJson = readBundledAsset(),
            installedIdentity = InstalledBuildIdentity(
                versionName = "0.25.0",
                versionCode = 2500,
                distribution = "github",
                buildId = "",
                gitCommit = "ffa1295d4904601f8052ebc84006b174f96b9fbd",
                worktreeState = InstalledBuildIdentity.WORKTREE_CLEAN,
            ),
        ) as PatchHistoryLoadState.Loaded
        assertEquals(PatchHistoryIdentityStatus.UNAVAILABLE, gitOnlyNoBuildId.identityStatus)
        assertTrue(gitOnlyNoBuildId.currentEntries.isEmpty())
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
            listOf("deepshu-0.25.0-qa-sidebyside-20261227"),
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
