package com.labteto.dshmobile.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The three Round H updater defects, pinned by tests.
 *
 * 1. Every non-2xx answer used to become one `null`, so a repository with no published release read
 *    as "couldn't reach GitHub" and the automatic-check stamp was reset, making the app ask again on
 *    every return to the foreground. [classifyLatest] keeps "no release" and "no answer" apart.
 * 2. `draft` and `prerelease` were not read at all, so an unpublished `v9.0.0-rc1` outranked the
 *    installed build. [isOfferableRelease] refuses both before the version comparison.
 * 3. The release page URL was accepted if it merely started with `https://`, so a feed that is not
 *    GitHub's could point the dialog anywhere. [releasePageUrl] accepts only this repository's own
 *    page on `github.com`.
 *
 * Every case here is a pure function: no server, no Android context, no store.
 */
class UpdateCheckerContractTest {

    private val feed = UpdateFeed.GitHub

    private fun releaseDocument(
        tag: String,
        draft: Boolean = false,
        prerelease: Boolean = false,
        htmlUrl: String = "https://github.com/${UpdateFeed.REPO}/releases/tag/$tag",
    ): String = """
        {
          "tag_name": "$tag",
          "html_url": "$htmlUrl",
          "draft": $draft,
          "prerelease": $prerelease,
          "body": "notes",
          "assets": []
        }
    """.trimIndent()

    // ---------------------------------------------------------------- 1. 404 vs failure vs answer

    @Test
    fun `a 404 is a repository with no release, not a network failure`() {
        assertEquals(LatestFetch.NoRelease, classifyLatest(404, "{\"message\":\"Not Found\"}"))
    }

    @Test
    fun `a 200 with a release document is an answer`() {
        val fetched = classifyLatest(200, releaseDocument("v1.2.3"))
        assertTrue("expected Ok, got $fetched", fetched is LatestFetch.Ok)
        assertEquals("v1.2.3", (fetched as LatestFetch.Ok).release.tagName)
    }

    @Test
    fun `rate limits, refusals and server errors are failures worth retrying`() {
        listOf(401, 403, 429, 500, 502, 503).forEach { status ->
            assertEquals("status $status", LatestFetch.Failed, classifyLatest(status, "{}"))
        }
    }

    @Test
    fun `a successful status with no body is a failure, not an empty release`() {
        assertEquals(LatestFetch.Failed, classifyLatest(200, null))
    }

    @Test
    fun `a body that does not parse is a failure`() {
        assertEquals(LatestFetch.Failed, classifyLatest(200, "not json at all"))
    }

    @Test
    fun `the decoder is the only thing that decides what a release document is`() {
        // Proves the status mapping and the parsing are separable: a stub decoder makes any body
        // a release, and the same 404 still answers "no release".
        val stub = { _: String -> GithubRelease(tagName = "v9.9.9") }
        assertEquals(LatestFetch.Ok(GithubRelease(tagName = "v9.9.9")), classifyLatest(200, "x", stub))
        assertEquals(LatestFetch.NoRelease, classifyLatest(404, "x", stub))
    }

    // -------------------------------------------------------- 2. draft and prerelease are refused

    @Test
    fun `a published release is offerable`() {
        assertTrue(isOfferableRelease(GithubRelease(tagName = "v1.2.3")))
    }

    @Test
    fun `a draft is not offered even when its tag is far ahead`() {
        val draft = GithubRelease(tagName = "v9.0.0", draft = true)
        assertFalse(isOfferableRelease(draft))
        assertTrue("the tag itself still parses as newer", isNewerVersion(draft.tagName, "1.0.0"))
    }

    @Test
    fun `a prerelease is not offered on the stable channel`() {
        val candidate = GithubRelease(tagName = "v1.5.0-rc1", prerelease = true)
        assertFalse(isOfferableRelease(candidate))
        assertTrue("the tag itself still parses as newer", isNewerVersion(candidate.tagName, "1.4.0"))
    }

    @Test
    fun `the two flags are read from the wire, not assumed`() {
        val draft = classifyLatest(200, releaseDocument("v2.0.0", draft = true))
        assertTrue(draft is LatestFetch.Ok)
        assertTrue((draft as LatestFetch.Ok).release.draft)
        assertFalse(draft.release.prerelease)

        val candidate = classifyLatest(200, releaseDocument("v2.0.0", prerelease = true))
        assertTrue(candidate is LatestFetch.Ok)
        assertTrue((candidate as LatestFetch.Ok).release.prerelease)
        assertFalse(candidate.release.draft)
    }

    @Test
    fun `a release document without the flags reads as published and stable`() {
        val fetched = classifyLatest(200, """{"tag_name":"v1.0.0","html_url":"","assets":[]}""")
        assertTrue(fetched is LatestFetch.Ok)
        val release = (fetched as LatestFetch.Ok).release
        assertFalse(release.draft)
        assertFalse(release.prerelease)
        assertTrue(isOfferableRelease(release))
    }

    // ----------------------------------------------------------- 3. the release page is this repo

    @Test
    fun `this repository's own release page is kept`() {
        val own = "https://github.com/${UpdateFeed.REPO}/releases/tag/v1.2.3"
        assertEquals(own, releasePageUrl(own, feed))
    }

    @Test
    fun `another repository on github is refused`() {
        val other = "https://github.com/sorsama/deepseek-harness-mobile/releases/tag/v1.2.3"
        assertEquals(feed.releasesPageUrl, releasePageUrl(other, feed))
    }

    @Test
    fun `a lookalike path is refused because the prefix ends with a slash`() {
        val lookalike = "https://github.com/${UpdateFeed.REPO}-evil/releases/tag/v1.2.3"
        assertEquals(feed.releasesPageUrl, releasePageUrl(lookalike, feed))
    }

    @Test
    fun `dot segments cannot escape the repository path`() {
        val escape = "https://github.com/${UpdateFeed.REPO}/../../evil/releases/tag/v1"
        assertEquals(feed.releasesPageUrl, releasePageUrl(escape, feed))
    }

    @Test
    fun `another host is refused even over https`() {
        listOf(
            "https://example.com/${UpdateFeed.REPO}/releases/tag/v1",
            "https://github.com.evil.example/${UpdateFeed.REPO}/releases/tag/v1",
            "https://raw.githubusercontent.com/${UpdateFeed.REPO}/releases/tag/v1",
        ).forEach { candidate ->
            assertEquals(candidate, feed.releasesPageUrl, releasePageUrl(candidate, feed))
        }
    }

    @Test
    fun `plain http and a non-default port are refused`() {
        listOf(
            "http://github.com/${UpdateFeed.REPO}/releases/tag/v1",
            "https://github.com:8443/${UpdateFeed.REPO}/releases/tag/v1",
        ).forEach { candidate ->
            assertEquals(candidate, feed.releasesPageUrl, releasePageUrl(candidate, feed))
        }
    }

    @Test
    fun `credentials in the url are refused`() {
        val withCredential = "https://user:pass@github.com/${UpdateFeed.REPO}/releases/tag/v1"
        assertEquals(feed.releasesPageUrl, releasePageUrl(withCredential, feed))
    }

    @Test
    fun `an unparseable or empty url falls back to the feed's own page`() {
        listOf("", "not a url", "//github.com/x", "javascript:alert(1)").forEach { candidate ->
            assertEquals(candidate, feed.releasesPageUrl, releasePageUrl(candidate, feed))
        }
    }

    @Test
    fun `the local debug feed keeps its own page rather than github's`() {
        // A debug build pointed at a local feed must not be sent to github.com: the fallback is the
        // feed's own page, which the feed derived from its base URL.
        val local = UpdateFeed(
            latestReleaseUrl = "http://10.0.2.2:8787/feed/repos/${UpdateFeed.REPO}/releases/latest",
            releasesPageUrl = "http://10.0.2.2:8787/feed/releases/latest",
            policy = DownloadHostPolicy { true },
        )
        assertEquals(local.releasesPageUrl, releasePageUrl("https://github.com/${UpdateFeed.REPO}/releases/tag/v1", local))
        assertEquals(local.releasesPageUrl, releasePageUrl("http://10.0.2.2:8787/feed/releases/tag/v1", local))
    }

    @Test
    fun `the release page policy is not the download policy`() {
        // The download policy admits GitHub's asset CDN hosts; the page policy must not, because a
        // page is opened in a browser and those hosts serve files, not pages.
        assertTrue(feed.policy.allowsUrl("https://objects.githubusercontent.com/x"))
        assertEquals(
            feed.releasesPageUrl,
            releasePageUrl("https://objects.githubusercontent.com/${UpdateFeed.REPO}/releases/tag/v1", feed),
        )
    }
}
