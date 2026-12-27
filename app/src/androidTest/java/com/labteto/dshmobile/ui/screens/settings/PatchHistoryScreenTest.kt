package com.labteto.dshmobile.ui.screens.settings

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.test.platform.app.InstrumentationRegistry
import com.labteto.dshmobile.R
import com.labteto.dshmobile.ui.theme.DshTheme
import org.junit.Rule
import org.junit.Test

class PatchHistoryScreenTest {
    @get:Rule val compose = createComposeRule()

    private fun str(resId: Int, vararg args: Any): String =
        InstrumentationRegistry.getInstrumentation().targetContext.getString(resId, *args)

    private fun expectedSummary(idSummary: String, enSummary: String): String {
        val tag = InstrumentationRegistry.getInstrumentation().targetContext.resources
            .configuration.locales.get(0)?.toLanguageTag() ?: "in"
        return if (tag.startsWith("in", ignoreCase = true) || tag.startsWith("id", ignoreCase = true)) {
            idSummary
        } else {
            enSummary
        }
    }

    private val threeSameVersionCatalog = """
        {
          "schemaVersion": 1,
          "component": "deepshu-apk",
          "releasesUrl": "https://github.com/tmttimo5ratag/deepshu/releases",
          "entries": [
            {
              "id": "cand-1",
              "component": "deepshu-apk",
              "version": "0.25.0",
              "versionCode": 2500,
              "buildId": "build-cand-1",
              "distributions": ["github", "play"],
              "date": "2026-12-26",
              "status": "QA",
              "stage": "committed",
              "summary": "Ringkasan kandidat satu.",
              "summaryEn": "Summary of candidate one."
            },
            {
              "id": "cand-2",
              "component": "deepshu-apk",
              "version": "0.25.0",
              "versionCode": 2500,
              "buildId": "build-cand-2",
              "distributions": ["github", "play"],
              "commitSha": "0123456789abcdef0123456789abcdef01234567",
              "date": "2026-12-26",
              "status": "QA",
              "stage": "pushed",
              "summary": "Ringkasan kandidat dua.",
              "summaryEn": "Summary of candidate two."
            },
            {
              "id": "cand-3",
              "component": "deepshu-apk",
              "version": "0.25.0",
              "versionCode": 2500,
              "buildId": "build-cand-3",
              "distributions": ["github"],
              "date": "2026-12-24",
              "status": "PARTIAL",
              "stage": "pushed",
              "summary": "Ringkasan kandidat tiga.",
              "summaryEn": "Summary of candidate three."
            }
          ]
        }
    """.trimIndent()

    @Test
    fun verifiedBuildShowsOnlyMatchedEntryAndSeparatesOtherSameVersionCandidates() {
        compose.setContent {
            DshTheme {
                PatchHistoryDialog(
                    onDismiss = {},
                    installedIdentity = InstalledBuildIdentity(
                        versionName = "0.25.0",
                        versionCode = 2500,
                        distribution = "github",
                        buildId = "build-cand-2",
                        gitCommit = "0123456789abcdef0123456789abcdef01234567",
                        worktreeState = InstalledBuildIdentity.WORKTREE_CLEAN,
                    ),
                    rawJsonOverride = threeSameVersionCatalog,
                )
            }
        }
        compose.waitForIdle()

        val s1 = expectedSummary("Ringkasan kandidat satu.", "Summary of candidate one.")
        val s2 = expectedSummary("Ringkasan kandidat dua.", "Summary of candidate two.")
        val s3 = expectedSummary("Ringkasan kandidat tiga.", "Summary of candidate three.")

        compose.onNodeWithText(str(R.string.patch_history_identity_verified)).assertIsDisplayed()
        compose.onNodeWithText(s2).assertIsDisplayed()
        compose.onNodeWithText(s1).assertDoesNotExist()
        compose.onNodeWithText(s3).assertDoesNotExist()

        val showOtherLabel = str(R.string.patch_history_show_other_versions, 2)
        compose.onNode(hasScrollToIndexAction()).performScrollToNode(hasText(showOtherLabel))
        compose.onNodeWithText(showOtherLabel).performClick()
        compose.waitForIdle()

        compose.onNode(hasScrollToIndexAction()).performScrollToNode(hasText(s1))
        compose.onNodeWithText(s1).assertIsDisplayed()
        compose.onNode(hasScrollToIndexAction()).performScrollToNode(hasText(s3))
        compose.onNodeWithText(s3).assertIsDisplayed()
    }

    @Test
    fun unpinnedOrUnknownMetadataShowsConservativeWarningInsteadOfVerified() {
        compose.setContent {
            DshTheme {
                PatchHistoryDialog(
                    onDismiss = {},
                    installedIdentity = InstalledBuildIdentity(
                        versionName = "0.25.0",
                        versionCode = 2500,
                        distribution = "github",
                        buildId = "build-cand-1",
                        gitCommit = "",
                        worktreeState = InstalledBuildIdentity.WORKTREE_UNKNOWN,
                    ),
                    rawJsonOverride = threeSameVersionCatalog,
                )
            }
        }
        compose.waitForIdle()

        compose.onNodeWithText(str(R.string.patch_history_identity_verified)).assertDoesNotExist()
        compose.onNodeWithText(str(R.string.patch_history_identity_candidate_title)).assertIsDisplayed()
        compose.onNodeWithText(expectedSummary("Ringkasan kandidat satu.", "Summary of candidate one.")).assertIsDisplayed()
    }

    @Test
    fun unavailableIdentityShowsHonestWarningWithoutClaimingEntries() {
        compose.setContent {
            DshTheme {
                PatchHistoryDialog(
                    onDismiss = {},
                    installedIdentity = InstalledBuildIdentity(
                        versionName = "0.25.0",
                        versionCode = 2500,
                        distribution = "github",
                        buildId = "",
                        gitCommit = "",
                    ),
                    rawJsonOverride = threeSameVersionCatalog,
                )
            }
        }
        compose.waitForIdle()

        compose.onNodeWithText(str(R.string.patch_history_identity_unavailable_title)).assertIsDisplayed()
        compose.onNodeWithText(expectedSummary("Ringkasan kandidat satu.", "Summary of candidate one.")).assertDoesNotExist()
        compose.onNodeWithText(expectedSummary("Ringkasan kandidat dua.", "Summary of candidate two.")).assertDoesNotExist()
    }

    @Test
    fun ambiguousIdentityShowsConflictWarningWithoutGuessing() {
        val colliding = """
            {
              "schemaVersion": 1,
              "component": "deepshu-apk",
              "entries": [
                {
                  "id": "dup-a",
                  "component": "deepshu-apk",
                  "version": "0.25.0",
                  "versionCode": 2500,
                  "buildId": "dup-build",
                  "distributions": ["github"],
                  "date": "2026-12-26",
                  "status": "QA",
                  "stage": "committed",
                  "summary": "Duplikat A.",
                  "summaryEn": "Duplicate A."
                },
                {
                  "id": "dup-b",
                  "component": "deepshu-apk",
                  "version": "0.25.0",
                  "versionCode": 2500,
                  "buildId": "dup-build",
                  "distributions": ["github"],
                  "date": "2026-12-26",
                  "status": "QA",
                  "stage": "pushed",
                  "summary": "Duplikat B.",
                  "summaryEn": "Duplicate B."
                }
              ]
            }
        """.trimIndent()

        compose.setContent {
            DshTheme {
                PatchHistoryDialog(
                    onDismiss = {},
                    installedIdentity = InstalledBuildIdentity(
                        versionName = "0.25.0",
                        versionCode = 2500,
                        distribution = "github",
                        buildId = "dup-build",
                    ),
                    rawJsonOverride = colliding,
                )
            }
        }
        compose.waitForIdle()

        compose.onNodeWithText(str(R.string.patch_history_identity_ambiguous_title)).assertIsDisplayed()
        compose.onNodeWithText(expectedSummary("Duplikat A.", "Duplicate A.")).assertDoesNotExist()
        compose.onNodeWithText(expectedSummary("Duplikat B.", "Duplicate B.")).assertDoesNotExist()
    }

    @Test
    fun dirtyWorktreeShowsModifiedWarningAlongsideCandidate() {
        compose.setContent {
            DshTheme {
                PatchHistoryDialog(
                    onDismiss = {},
                    installedIdentity = InstalledBuildIdentity(
                        versionName = "0.25.0",
                        versionCode = 2500,
                        distribution = "github",
                        buildId = "build-cand-1",
                        gitCommit = "0123456789abcdef0123456789abcdef01234567",
                        worktreeState = InstalledBuildIdentity.WORKTREE_DIRTY,
                    ),
                    rawJsonOverride = threeSameVersionCatalog,
                )
            }
        }
        compose.waitForIdle()

        compose.onNodeWithText(str(R.string.patch_history_identity_dirty_title)).assertIsDisplayed()
        compose.onNodeWithText(expectedSummary("Ringkasan kandidat satu.", "Summary of candidate one.")).assertIsDisplayed()
    }

    @Test
    fun missingAndInvalidJsonRenderHonestErrors() {
        compose.setContent {
            DshTheme {
                PatchHistoryDialog(
                    onDismiss = {},
                    installedIdentity = InstalledBuildIdentity(
                        versionName = "0.25.0",
                        versionCode = 2500,
                        distribution = "github",
                        buildId = "build-cand-1",
                    ),
                    rawJsonOverride = "{broken-json",
                )
            }
        }
        compose.waitForIdle()

        compose.onNodeWithText(str(R.string.patch_history_invalid_title)).assertIsDisplayed()
    }

    @Test
    fun qaApplicationIdBadgeAndConservativeIdentityRenderCleanly() {
        val qaCatalog = """
            {
              "schemaVersion": 1,
              "component": "deepshu-apk",
              "entries": [
                {
                  "id": "qa-cand",
                  "component": "deepshu-apk",
                  "version": "0.25.0",
                  "versionCode": 2500,
                  "buildId": "deepshu-0.25.0-qa-sidebyside-20261227",
                  "distributions": ["github"],
                  "applicationIds": ["com.deepshu.mobile.qa"],
                  "commitSha": "",
                  "date": "2026-12-27",
                  "status": "QA",
                  "stage": "pushed",
                  "summary": "Ringkasan QA berdampingan.",
                  "summaryEn": "Side-by-side QA summary."
                }
              ]
            }
        """.trimIndent()

        compose.setContent {
            DshTheme {
                PatchHistoryDialog(
                    onDismiss = {},
                    installedIdentity = InstalledBuildIdentity(
                        versionName = "0.25.0",
                        versionCode = 2500,
                        distribution = "github",
                        buildId = "deepshu-0.25.0-qa-sidebyside-20261227",
                        gitCommit = "0123456789abcdef0123456789abcdef01234567",
                        worktreeState = InstalledBuildIdentity.WORKTREE_CLEAN,
                        applicationId = "com.deepshu.mobile.qa",
                    ),
                    rawJsonOverride = qaCatalog,
                )
            }
        }
        compose.waitForIdle()

        compose.onNodeWithText("com.deepshu.mobile.qa").assertIsDisplayed()
        compose.onNodeWithText(str(R.string.patch_history_identity_candidate_title)).assertIsDisplayed()
        compose.onNodeWithText(str(R.string.patch_history_identity_verified)).assertDoesNotExist()
        compose.onNodeWithText(expectedSummary("Ringkasan QA berdampingan.", "Side-by-side QA summary.")).assertIsDisplayed()
    }
}
