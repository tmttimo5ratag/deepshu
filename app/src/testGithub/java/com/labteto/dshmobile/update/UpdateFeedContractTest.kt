package com.labteto.dshmobile.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The feed's contract: the app repository, the two URLs derived from it, and host-policy acceptance.
 * Pure constants, no network. It pins what the updater points at, so a later edit cannot quietly
 * send release checks back to the backend harness or the upstream fixture repository.
 */
class UpdateFeedContractTest {

    @Test
    fun `the repo is the app repository`() {
        assertEquals("tmttimo5ratag/deepshu", UpdateFeed.REPO)
    }

    @Test
    fun `latestReleaseUrl is derived from REPO`() {
        assertEquals(
            "https://api.github.com/repos/tmttimo5ratag/deepshu/releases/latest",
            UpdateFeed.GitHub.latestReleaseUrl,
        )
    }

    @Test
    fun `releasesPageUrl is derived from REPO`() {
        assertEquals(
            "https://github.com/tmttimo5ratag/deepshu/releases/latest",
            UpdateFeed.GitHub.releasesPageUrl,
        )
    }

    @Test
    fun `both URLs are accepted by the GitHub host policy`() {
        assertTrue(
            "latestReleaseUrl must pass DownloadHostPolicy.GitHub",
            DownloadHostPolicy.GitHub.allowsUrl(UpdateFeed.GitHub.latestReleaseUrl),
        )
        assertTrue(
            "releasesPageUrl must pass DownloadHostPolicy.GitHub",
            DownloadHostPolicy.GitHub.allowsUrl(UpdateFeed.GitHub.releasesPageUrl),
        )
    }

    @Test
    fun `the feed URLs are plain https with no credentials`() {
        assertTrue(UpdateFeed.GitHub.latestReleaseUrl.startsWith("https://"))
        assertTrue(UpdateFeed.GitHub.releasesPageUrl.startsWith("https://"))
        assertFalse(UpdateFeed.GitHub.latestReleaseUrl.contains("@"))
        assertFalse(UpdateFeed.GitHub.releasesPageUrl.contains("@"))
    }

    // ---- Regression: the updater must not point back at the backend or the upstream --------

    @Test
    fun `REPO does not name the backend harness`() {
        assertFalse(
            "REPO must not name the backend harness",
            UpdateFeed.REPO.contains("deepseek-harness-uncensored-id"),
        )
    }

    @Test
    fun `REPO does not name the upstream fixture repository`() {
        assertFalse(
            "REPO must not name the upstream fixture repository",
            UpdateFeed.REPO.contains("deepseek-harness-mobile"),
        )
    }
}
