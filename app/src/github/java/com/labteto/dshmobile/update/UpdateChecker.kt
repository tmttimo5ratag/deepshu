package com.labteto.dshmobile.update

import com.labteto.dshmobile.connection.HostsStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The subset of a GitHub release this app reads.
 *
 * [draft] and [prerelease] are read even though `releases/latest` already excludes both: a feed this
 * build was pointed at — the debug override, or anything standing in front of GitHub — need not be
 * GitHub's own endpoint, and a release its author has not published is not something to offer.
 */
@Serializable
internal data class GithubRelease(
    @SerialName("tag_name") val tagName: String = "",
    @SerialName("html_url") val htmlUrl: String = "",
    /** The release notes, in GitHub's Markdown. */
    val body: String? = null,
    val assets: List<GithubAsset> = emptyList(),
    /** An unpublished draft: visible to its author, never offered here. */
    val draft: Boolean = false,
    /** A pre-release: the stable channel does not offer it. */
    val prerelease: Boolean = false,
)

@Serializable
internal data class GithubAsset(
    val name: String = "",
    @SerialName("browser_download_url") val downloadUrl: String = "",
    val size: Long = -1,
)

/**
 * What asking for the latest release produced.
 *
 * The three cases are kept apart because they mean different things and used to collapse into one
 * `null`. A repository that has published no release is a *successful* check with nothing to offer;
 * a request that never got an answer is a failure worth retrying. Reporting both as "could not reach
 * GitHub" told the reader the network was down when the project simply had no release yet, and
 * resetting the automatic-check stamp on both made a release-less repository ask again on every
 * return to the app.
 */
internal sealed interface LatestFetch {
    /** The endpoint answered with a release document. */
    data class Ok(val release: GithubRelease) : LatestFetch

    /** The endpoint answered 404: this repository has no published release. */
    data object NoRelease : LatestFetch

    /** No usable answer: offline, timed out, rate limited, refused, or a body that did not parse. */
    data object Failed : LatestFetch
}


/** One file attached to a release, by the name GitHub lists it under; [size] is -1 when unknown. */
data class ReleaseAsset(val name: String, val url: String, val size: Long = -1)

/**
 * A release newer than the running build.
 *
 * [apk] and [checksums] are what the in-app download and "install via Termux" need, and are null
 * when the release carries no such files; the release page at [url] is always there. [notes] are
 * the release notes in Markdown, when the release has any.
 */
data class AvailableUpdate(
    val version: String,
    val url: String,
    val apk: ReleaseAsset? = null,
    val checksums: ReleaseAsset? = null,
    val notes: String? = null,
)

/** Release notes longer than this are cut, with a link to the release page for the rest. */
internal const val MAX_NOTES_CHARS = 6_000

/**
 * The APK to install and the checksum file to verify it with, out of a release's assets.
 *
 * The release workflow uploads `app-release.apk` and `SHA256SUMS.txt`; the APK is matched by
 * that name first and by extension second, so a renamed asset still installs. Only URLs [allowed]
 * accepts are considered: by default `https://` ones, because the URL is spliced into a shell
 * command in Termux; the in-app updater passes its [DownloadHostPolicy], which is stricter still.
 */
internal fun pickReleaseAssets(
    assets: List<ReleaseAsset>,
    allowed: (String) -> Boolean = { it.startsWith("https://") },
): Pair<ReleaseAsset?, ReleaseAsset?> {
    val safe = assets.filter { allowed(it.url) && it.name.isNotBlank() }
    val apk = safe.firstOrNull { it.name == "app-release.apk" }
        ?: safe.firstOrNull { it.name.endsWith(".apk", ignoreCase = true) }
    val sums = safe.firstOrNull { it.name.equals("SHA256SUMS.txt", ignoreCase = true) }
    return apk to sums
}

/** Release notes as the dialog shows them: trimmed, empty as null, and cut at [MAX_NOTES_CHARS]. */
internal fun trimNotes(body: String?): String? {
    val text = body?.trim()?.takeIf { it.isNotEmpty() } ?: return null
    return if (text.length > MAX_NOTES_CHARS) text.take(MAX_NOTES_CHARS).trimEnd() + "\n\n…" else text
}

/**
 * The release page the dialog may open, given the URL the release metadata carried.
 *
 * The page URL is data from the network, so a feed that is not GitHub's — the debug override, or
 * anything standing in front of GitHub — could point the dialog at any site. Only this repository's
 * own releases page is accepted: HTTPS, `github.com`, the default port, no credentials in the URL,
 * and a path under `/tmttimo5ratag/deepshu/`. Everything else falls back to the feed's own releases
 * page, which is derived from the feed rather than from the response.
 *
 * The trailing slash in the path prefix matters: `/tmttimo5ratag/deepshu-evil/...` must not pass.
 * `HttpUrl` normalizes dot segments before this runs, so `/tmttimo5ratag/deepshu/../../x` has
 * already become `/x` and is refused.
 *
 * This is a separate policy from [DownloadHostPolicy]: the release page is opened in a browser, the
 * APK is downloaded by this app, and the two do not accept the same set of URLs.
 *
 * The feed is consulted before the URL. Only the real GitHub feed can ever yield a GitHub page; a
 * debug build running against a local test feed always answers with that feed's own page, so a
 * release document served locally cannot send the browser to github.com.
 */
internal fun releasePageUrl(candidate: String, feed: UpdateFeed): String {
    if (feed != UpdateFeed.GitHub) return feed.releasesPageUrl
    val url = candidate.toHttpUrlOrNull() ?: return feed.releasesPageUrl
    val ownPage = url.isHttps &&
        url.port == 443 &&
        url.host == "github.com" &&
        url.username.isEmpty() &&
        url.password.isEmpty() &&
        url.encodedPath.startsWith("/${UpdateFeed.REPO}/")
    return if (ownPage) url.toString() else feed.releasesPageUrl
}

/**
 * Is this release one the stable channel may offer?
 *
 * A draft is unpublished and a pre-release is not stable, so neither is offered whatever its tag
 * says. The check runs before the version comparison: a `v9.0.0-rc1` draft must not be able to
 * outrank the installed build and then be filtered afterwards.
 */
internal fun isOfferableRelease(release: GithubRelease): Boolean = !release.draft && !release.prerelease


/**
 * Is [candidate] a later version than [current]?
 *
 * Compares the numeric core only, so a `v` prefix and any `-rc1`/`-beta` suffix are ignored — which
 * also means a pre-release of a version already installed does not count as newer. Anything
 * unparseable in a component reads as 0 rather than throwing: a malformed tag should mean "no
 * update", never a crash on a screen the user did not ask for.
 *
 * A free function so the comparison can be tested without a network.
 */
internal fun isNewerVersion(candidate: String, current: String): Boolean {
    fun parts(value: String): List<Int> = value.trim()
        .removePrefix("v")
        .substringBefore('-')
        .substringBefore('+')
        .split('.')
        .map { it.trim().toIntOrNull() ?: 0 }

    val a = parts(candidate)
    val b = parts(current)
    if (a.all { it == 0 }) return false
    for (i in 0 until maxOf(a.size, b.size)) {
        val left = a.getOrElse(i) { 0 }
        val right = b.getOrElse(i) { 0 }
        if (left != right) return left > right
    }
    return false
}

/**
 * Turn one HTTP answer into a [LatestFetch].
 *
 * Pure on purpose: the mapping is the part that was wrong — every non-2xx became "could not reach
 * GitHub", so a repository with no release read as a network failure — and a pure function can be
 * tested for each status without a server, a context, or a store.
 *
 * @param status the HTTP status code.
 * @param body the response body, or null when the response carried none.
 * @param decode parses a release document; the default is the real JSON decoder.
 */
internal fun classifyLatest(
    status: Int,
    body: String?,
    decode: (String) -> GithubRelease = { raw ->
        Json { ignoreUnknownKeys = true }.decodeFromString(GithubRelease.serializer(), raw)
    },
): LatestFetch = when {
    // GitHub answers 404 for a repository with no published release. The request succeeded; the
    // repository simply has nothing to offer.
    status == 404 -> LatestFetch.NoRelease
    // 403/429 rate limits, 401 refused credentials, 5xx GitHub's own trouble: no answer about
    // releases, so the check may be retried.
    status !in 200..299 -> LatestFetch.Failed
    body == null -> LatestFetch.Failed
    else -> runCatching { LatestFetch.Ok(decode(body)) }.getOrElse { LatestFetch.Failed }
}

/**
 * Asks GitHub whether a newer release exists.
 *
 * This is the only request the app itself makes to anything other than the harness the user
 * pointed it at, which is why it is behind a setting and why it never blocks anything: a failure
 * — offline, rate limited, no releases yet — leaves [available] null and is not reported. A
 * release the user has already declined stays declined until a later one appears. (Installing
 * through Termux downloads the APK too, but that is Termux fetching a file the user just asked
 * for, not this app phoning anywhere.)
 */
@Singleton
class UpdateChecker @Inject constructor(
    private val client: OkHttpClient,
    private val hostsStore: HostsStore,
    private val feeds: UpdateFeedSource,
) {
    private val _available = MutableStateFlow<AvailableUpdate?>(null)

    /** The update to offer, or null when there is none, none wanted, or none confirmed yet. */
    val available: StateFlow<AvailableUpdate?> = _available.asStateFlow()

    private val _latest = MutableStateFlow<AvailableUpdate?>(null)

    /**
     * The newest release known to be ahead of this build, whether or not the person declined it.
     * Settings shows it beside the version, so "Later" in the dialog never hides the way to update.
     */
    val latest: StateFlow<AvailableUpdate?> = _latest.asStateFlow()

    /** When the automatic check last ran, so a warm reopen can decide whether to run it again. */
    @Volatile
    private var lastAutoCheckAt = 0L

    /**
     * The automatic check: on start, and again when the app comes back to the foreground after
     * [AUTO_CHECK_INTERVAL_MS]. The old once-per-process latch meant a phone that keeps the app in
     * memory for days never asked again, which is why a release published after the last cold
     * start was never offered.
     */
    suspend fun checkOnce(currentVersion: String) {
        val now = System.currentTimeMillis()
        if (now - lastAutoCheckAt < AUTO_CHECK_INTERVAL_MS) return
        val settings = runCatching { hostsStore.settingsOnce() }.getOrNull() ?: return
        if (!settings.updateCheckEnabled) return
        // Stamped only once a check really runs, so switching the check on is honoured at the
        // next resume rather than up to six hours later.
        lastAutoCheckAt = now
        when (check(currentVersion, ignoreDismissed = false)) {
            // GitHub answered. Whether there is a release, no release yet, or one already
            // installed, the question was answered: the next check waits the full interval.
            is CheckOutcome.Available, is CheckOutcome.UpToDate,
            is CheckOutcome.Dismissed, CheckOutcome.NoRelease -> Unit
            // The request never got an answer. Retry sooner than six hours, but not on every
            // return to the app: a phone that keeps this process in memory would otherwise ask
            // again on every resume, which is the repeated checking this stamp exists to stop.
            CheckOutcome.Unreachable ->
                lastAutoCheckAt = now - (AUTO_CHECK_INTERVAL_MS - AUTO_RETRY_INTERVAL_MS)
        }
    }

    /**
     * The manual check from Settings. Ignores the automatic-check switch (the user just asked) and
     * the dismissed version (asking again is withdrawing the dismissal), and reports every outcome
     * — including "up to date" and "could not reach GitHub" — because a button that says nothing
     * when there is nothing to offer looks broken.
     */
    suspend fun checkNow(currentVersion: String): CheckOutcome = check(currentVersion, ignoreDismissed = true)

    /**
     * The check the daily background job makes: like the automatic one, it respects a declined
     * release, but it does not touch the foreground rate limit.
     */
    suspend fun checkInBackground(currentVersion: String): CheckOutcome = check(currentVersion, ignoreDismissed = false)

    private suspend fun check(currentVersion: String, ignoreDismissed: Boolean): CheckOutcome {
        val feed = feeds.current()
        val release = when (val fetched = fetchLatest(feed)) {
            is LatestFetch.Ok -> fetched.release
            // The repository has published nothing. That is an answer, not a failure: there is no
            // update to offer and nothing to retry, so the reader is told exactly that.
            LatestFetch.NoRelease -> {
                _available.value = null
                _latest.value = null
                return CheckOutcome.NoRelease
            }
            LatestFetch.Failed -> return CheckOutcome.Unreachable
        }
        // Stable channel: a draft or a pre-release is not offered, whatever its tag says. This
        // runs before the version comparison so an unpublished `v9.0.0-rc1` cannot outrank the
        // installed build and then be discarded afterwards.
        if (!isOfferableRelease(release)) {
            _available.value = null
            _latest.value = null
            return CheckOutcome.NoRelease
        }
        val version = release.tagName.trim().removePrefix("v")
        if (version.isEmpty() || !isNewerVersion(version, currentVersion)) {
            _available.value = null
            _latest.value = null
            return CheckOutcome.UpToDate(version.ifEmpty { currentVersion })
        }
        val (apk, checksums) = pickReleaseAssets(
            release.assets.map { ReleaseAsset(it.name, it.downloadUrl, it.size) },
            allowed = { feed.policy.allowsUrl(it) },
        )
        val update = AvailableUpdate(
            version,
            releasePageUrl(release.htmlUrl, feed),
            apk,
            checksums,
            trimNotes(release.body),
        )
        _latest.value = update
        if (!ignoreDismissed) {
            val dismissed = runCatching { hostsStore.settingsOnce().dismissedUpdate }.getOrNull()
            if (dismissed == version) return CheckOutcome.Dismissed(version)
        }
        _available.value = update
        return CheckOutcome.Available(update)
    }

    /**
     * Offer [update] without asking GitHub: a download the updater found on disk after a restart,
     * still ahead of this build. A newer release found since wins.
     */
    fun offer(update: AvailableUpdate) {
        if (_latest.value?.let { isNewerVersion(it.version, update.version) } == true) return
        _latest.value = update
        _available.value = update
    }

    /** Stop offering [version]; a later release will still be offered. */
    suspend fun dismiss(version: String) {
        // [latest] keeps it: Settings still offers the update after "Later".
        _available.value = null
        runCatching { hostsStore.setDismissedUpdate(version) }
    }

    private suspend fun fetchLatest(feed: UpdateFeed): LatestFetch = withContext(Dispatchers.IO) {
        if (!feed.policy.allowsUrl(feed.latestReleaseUrl)) return@withContext LatestFetch.Failed
        val request = Request.Builder()
            .url(feed.latestReleaseUrl)
            .header("Accept", "application/vnd.github+json")
            .get()
            .build()
        try {
            client.newCall(request).execute().use { response ->
                classifyLatest(response.code, response.body?.string())
            }
        } catch (error: IOException) {
            // Offline, DNS, TLS, connect or read timeout: no answer was received.
            LatestFetch.Failed
        }
    }

    /** What a check found. */
    sealed interface CheckOutcome {
        data class Available(val update: AvailableUpdate) : CheckOutcome
        data class UpToDate(val latest: String) : CheckOutcome
        data class Dismissed(val version: String) : CheckOutcome
        /**
         * The check reached the release endpoint and there is nothing to offer: the repository has
         * published no release yet, or the only release it has is a draft or a pre-release. This is
         * distinct from [Unreachable] because the request succeeded.
         */
        data object NoRelease : CheckOutcome
        data object Unreachable : CheckOutcome
    }

    internal companion object {
        /** Six hours: often enough to notice a release the same day, rare enough to be free. */
        const val AUTO_CHECK_INTERVAL_MS = 6L * 60 * 60 * 1000

        /**
         * How long after a failed automatic check the next one may run. Long enough that a phone
         * resuming repeatedly does not ask on every foreground, short enough that a launch with no
         * network yet is retried the same session.
         */
        const val AUTO_RETRY_INTERVAL_MS = 5L * 60 * 1000
    }
}
