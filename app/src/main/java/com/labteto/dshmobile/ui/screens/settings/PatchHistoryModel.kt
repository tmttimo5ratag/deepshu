package com.labteto.dshmobile.ui.screens.settings

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * Kontrak data lokal/offline untuk layar "Yang Baru" (SHU Patch History & Release Notes v1.0).
 *
 * Seluruh pemrosesan bersifat murni tanpa dependensi Android agar dapat diuji langsung di JVM.
 */
@Serializable
data class PatchHistoryCatalog(
    val schemaVersion: Int,
    val component: String,
    val sourceOfTruth: String = "CHANGELOG.md",
    val updatedAt: String = "",
    val releasesUrl: String? = null,
    val entries: List<PatchHistoryEntry> = emptyList(),
)

@Serializable
data class PatchHistoryEntry(
    val id: String,
    val component: String,
    val version: String,
    val versionCode: Int? = null,
    val buildId: String = "",
    val distributions: List<String> = emptyList(),
    val applicationIds: List<String> = emptyList(),
    val commitSha: String = "",
    val candidateLabel: String = "",
    val date: String,
    val status: String,
    val stage: String,
    val summary: String,
    val summaryEn: String? = null,
    val added: List<String> = emptyList(),
    val fixed: List<String> = emptyList(),
    val changed: List<String> = emptyList(),
    val impact: String = "",
    val knownIssues: List<String> = emptyList(),
    val tests: PatchHistoryTests = PatchHistoryTests(),
    val evidence: PatchHistoryEvidence = PatchHistoryEvidence(),
    val artifacts: List<PatchHistoryArtifact> = emptyList(),
)

/** Identitas build APK yang tersedia saat kompilasi. */
data class InstalledBuildIdentity(
    val versionName: String,
    val versionCode: Int,
    val distribution: String,
    val buildId: String = "",
    val gitCommit: String = "",
    val worktreeState: String = WORKTREE_UNKNOWN,
    val applicationId: String = "",
) {
    companion object {
        const val WORKTREE_CLEAN = "clean"
        const val WORKTREE_DIRTY = "dirty"
        const val WORKTREE_UNKNOWN = "unknown"
    }
}

/** Status pembuktian identitas build terpasang terhadap entri di [PatchHistoryCatalog]. */
enum class PatchHistoryIdentityStatus {
    /** Tepat satu entri cocok dengan versi, versionCode, flavor, buildId, commitSha cocok, dan worktree clean. */
    VERIFIED,
    /** Label kandidat & versi cocok unik, tetapi bukti commit belum lengkap (commitSha/GIT_COMMIT kosong atau worktree unknown). */
    CANDIDATE_UNVERIFIED,
    /** Identitas kandidat cocok unik, tetapi APK dikompilasi dari working tree lokal yang berubah (dirty). */
    MODIFIED_WORKTREE,
    /** Identitas build saat kompilasi tidak tersedia atau tidak memadai untuk pembuktian. */
    UNAVAILABLE,
    /** Lebih dari satu entri cocok atau terjadi konflik metadata commit sehingga aplikasi tidak menebak. */
    AMBIGUOUS,
    /** Identitas build tersedia, tetapi tidak ada entri yang cocok untuk build atau flavor ini. */
    NO_MATCH,
}

@Serializable
data class PatchHistoryTests(
    val passed: List<String> = emptyList(),
    val failed: List<String> = emptyList(),
    val notRun: List<String> = emptyList(),
    val blocked: List<String> = emptyList(),
)

@Serializable
data class PatchHistoryEvidence(
    val branch: String = "",
    val baseCommit: String = "",
    val commits: List<String> = emptyList(),
    val ciRuns: List<String> = emptyList(),
    val issues: List<String> = emptyList(),
    val note: String = "",
)

@Serializable
data class PatchHistoryArtifact(
    val name: String,
    val target: String = "",
    val sha256: String = "",
)

enum class PatchHistoryStatus(val wire: String, val isWarning: Boolean) {
    WIP("WIP", true),
    QA("QA", true),
    PARTIAL("PARTIAL", true),
    BLOCKED("BLOCKED", true),
    FAIL("FAIL", true),
    STABLE("STABLE", false);

    companion object {
        fun fromWire(value: String): PatchHistoryStatus? =
            entries.firstOrNull { it.wire.equals(value.trim(), ignoreCase = true) }
    }
}

enum class PatchHistoryStage(val wire: String) {
    COMMITTED("committed"),
    PUSHED("pushed"),
    TESTED("tested"),
    RELEASED("released");

    companion object {
        fun fromWire(value: String): PatchHistoryStage? =
            entries.firstOrNull { it.wire.equals(value.trim(), ignoreCase = true) }
    }
}

/** Hasil pembacaan offline [PatchHistoryCatalog] yang dipetakan terhadap identitas APK terpasang. */
sealed interface PatchHistoryLoadState {
    /** Data berhasil dibaca dan dipetakan terhadap identitas build terpasang. */
    data class Loaded(
        val installedIdentity: InstalledBuildIdentity,
        val identityStatus: PatchHistoryIdentityStatus,
        val currentEntries: List<PatchHistoryEntry>,
        val otherEntries: List<PatchHistoryEntry>,
        val releasesUrl: String?,
        val sourceOfTruth: String,
    ) : PatchHistoryLoadState {
        val installedVersionName: String get() = installedIdentity.versionName
        val installedVersionCode: Int get() = installedIdentity.versionCode
    }

    /** File catatan tidak ditemukan di asset atau tidak dapat dibaca. */
    data object Missing : PatchHistoryLoadState

    /** Isi file catatan rusak, versi skema tidak didukung, atau status/tahap tidak valid. */
    data class Invalid(val reason: String) : PatchHistoryLoadState
}

object PatchHistoryParser {
    const val ASSET_PATH = "patch_history.json"
    const val SUPPORTED_SCHEMA_VERSION = 1
    const val COMPONENT_NAME = "deepshu-apk"

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = false
    }

    private val safeUrlSchemes = setOf("https://")
    private val forbiddenUrlMarkers = listOf("token=", "access_token=", "auth=", "key=", "secret=", "@")
    private val hexPrefixRegex = Regex("^[0-9a-f]{7,40}$")

    private enum class MatchOutcome {
        MATCHED,
        CONFLICT,
        NOT_MATCHED,
    }

    /**
     * Mem-parse JSON offline dan mencocokkan catatan berdasarkan identitas build lengkap.
     * Jika identitas tidak tersedia atau ambigu, [PatchHistoryLoadState.Loaded.currentEntries]
     * dikosongkan dan seluruh entri diletakkan di [PatchHistoryLoadState.Loaded.otherEntries].
     */
    fun loadFromJson(
        rawJson: String?,
        installedIdentity: InstalledBuildIdentity,
    ): PatchHistoryLoadState {
        if (rawJson.isNullOrBlank()) return PatchHistoryLoadState.Missing
        val catalog = try {
            json.decodeFromString(PatchHistoryCatalog.serializer(), rawJson)
        } catch (e: Exception) {
            return PatchHistoryLoadState.Invalid("JSON tidak valid: ${e.message ?: e::class.simpleName}")
        }
        if (catalog.schemaVersion != SUPPORTED_SCHEMA_VERSION) {
            return PatchHistoryLoadState.Invalid("Versi skema tidak didukung: ${catalog.schemaVersion}")
        }
        if (catalog.component.trim() != COMPONENT_NAME) {
            return PatchHistoryLoadState.Invalid("Komponen tidak didukung: ${catalog.component}")
        }
        val seenIds = HashSet<String>()
        for (entry in catalog.entries) {
            if (entry.id.isBlank() || entry.version.isBlank() || entry.date.isBlank() || entry.summary.isBlank()) {
                return PatchHistoryLoadState.Invalid("Entri memiliki field wajib yang kosong: ${entry.id}")
            }
            if (!seenIds.add(entry.id.trim())) {
                return PatchHistoryLoadState.Invalid("Duplikat id entri: ${entry.id}")
            }
            val status = PatchHistoryStatus.fromWire(entry.status)
                ?: return PatchHistoryLoadState.Invalid("Status tidak valid pada ${entry.id}: ${entry.status}")
            val stage = PatchHistoryStage.fromWire(entry.stage)
                ?: return PatchHistoryLoadState.Invalid("Tahap tidak valid pada ${entry.id}: ${entry.stage}")
            if (status == PatchHistoryStatus.STABLE && stage != PatchHistoryStage.RELEASED) {
                return PatchHistoryLoadState.Invalid("Status STABLE tidak boleh dipakai sebelum stage released pada ${entry.id}")
            }
        }

        val releasesUrl = sanitizeExternalUrl(catalog.releasesUrl)
        val sourceOfTruth = catalog.sourceOfTruth.ifBlank { "CHANGELOG.md" }

        val hasCoordinates = installedIdentity.versionName.isNotBlank() &&
            installedIdentity.versionCode > 0 &&
            installedIdentity.distribution.isNotBlank()
        val hasBuildId = installedIdentity.buildId.isNotBlank()

        if (!hasCoordinates || !hasBuildId) {
            return PatchHistoryLoadState.Loaded(
                installedIdentity = installedIdentity,
                identityStatus = PatchHistoryIdentityStatus.UNAVAILABLE,
                currentEntries = emptyList(),
                otherEntries = catalog.entries,
                releasesUrl = releasesUrl,
                sourceOfTruth = sourceOfTruth,
            )
        }

        val matchingBuildEntries = catalog.entries.filter {
            it.component.trim() == COMPONENT_NAME &&
                it.version.trim() == installedIdentity.versionName.trim() &&
                it.versionCode == installedIdentity.versionCode &&
                it.buildId.trim().isNotEmpty() &&
                it.buildId.trim() == installedIdentity.buildId.trim()
        }
        val matched = mutableListOf<PatchHistoryEntry>()
        var hasConflict = matchingBuildEntries.size > 1
        for (entry in catalog.entries) {
            when (evaluateBuildMatch(entry, installedIdentity)) {
                MatchOutcome.MATCHED -> matched.add(entry)
                MatchOutcome.CONFLICT -> hasConflict = true
                MatchOutcome.NOT_MATCHED -> Unit
            }
        }

        val (identityStatus, current, others) = when {
            hasConflict || matched.size > 1 -> Triple(
                PatchHistoryIdentityStatus.AMBIGUOUS,
                emptyList(),
                catalog.entries,
            )
            matched.isEmpty() -> Triple(
                PatchHistoryIdentityStatus.NO_MATCH,
                emptyList(),
                catalog.entries,
            )
            installedIdentity.worktreeState.trim().equals(InstalledBuildIdentity.WORKTREE_DIRTY, ignoreCase = true) -> {
                val winner = matched.single()
                Triple(
                    PatchHistoryIdentityStatus.MODIFIED_WORKTREE,
                    listOf(winner),
                    catalog.entries.filterNot { it.id == winner.id },
                )
            }
            else -> {
                val winner = matched.single()
                val installedCommit = installedIdentity.gitCommit.trim().lowercase()
                val entryCommit = winner.commitSha.trim().lowercase()
                val isClean = installedIdentity.worktreeState.trim()
                    .equals(InstalledBuildIdentity.WORKTREE_CLEAN, ignoreCase = true)
                val fullCommitVerified = isClean &&
                    hexPrefixRegex.matches(installedCommit) &&
                    hexPrefixRegex.matches(entryCommit) &&
                    commitsMatch(installedCommit, entryCommit)
                val resolvedStatus = if (fullCommitVerified) {
                    PatchHistoryIdentityStatus.VERIFIED
                } else {
                    PatchHistoryIdentityStatus.CANDIDATE_UNVERIFIED
                }
                Triple(
                    resolvedStatus,
                    listOf(winner),
                    catalog.entries.filterNot { it.id == winner.id },
                )
            }
        }

        return PatchHistoryLoadState.Loaded(
            installedIdentity = installedIdentity,
            identityStatus = identityStatus,
            currentEntries = current,
            otherEntries = others,
            releasesUrl = releasesUrl,
            sourceOfTruth = sourceOfTruth,
        )
    }

    /** Menentukan apakah [entry] cocok secara terverifikasi dengan [identity]. */
    fun matchesInstalledBuild(
        entry: PatchHistoryEntry,
        identity: InstalledBuildIdentity,
    ): Boolean = evaluateBuildMatch(entry, identity) == MatchOutcome.MATCHED

    private fun evaluateBuildMatch(
        entry: PatchHistoryEntry,
        identity: InstalledBuildIdentity,
    ): MatchOutcome {
        if (entry.version.trim() != identity.versionName.trim()) return MatchOutcome.NOT_MATCHED
        val code = entry.versionCode ?: return MatchOutcome.NOT_MATCHED
        if (code != identity.versionCode) return MatchOutcome.NOT_MATCHED

        val installedDist = identity.distribution.trim().lowercase()
        if (installedDist.isEmpty()) return MatchOutcome.NOT_MATCHED
        val entryDists = entry.distributions.map { it.trim().lowercase() }.filter { it.isNotEmpty() }
        if (installedDist !in entryDists) return MatchOutcome.NOT_MATCHED

        val entryAppIds = entry.applicationIds.map { it.trim() }.filter { it.isNotEmpty() }
        if (entryAppIds.isNotEmpty()) {
            val installedAppId = identity.applicationId.trim()
            if (installedAppId.isEmpty() || installedAppId !in entryAppIds) {
                return MatchOutcome.NOT_MATCHED
            }
        }

        val installedBuildId = identity.buildId.trim()
        val entryBuildId = entry.buildId.trim()
        val installedCommit = identity.gitCommit.trim().lowercase()
        val entryCommit = entry.commitSha.trim().lowercase()

        if (installedBuildId.isNotEmpty()) {
            if (entryBuildId.isEmpty() || entryBuildId != installedBuildId) {
                return MatchOutcome.NOT_MATCHED
            }
            if (installedCommit.isNotEmpty() && entryCommit.isNotEmpty() && !commitsMatch(installedCommit, entryCommit)) {
                return MatchOutcome.CONFLICT
            }
            return MatchOutcome.MATCHED
        }

        if (installedCommit.isNotEmpty() && entryCommit.isNotEmpty() && commitsMatch(installedCommit, entryCommit)) {
            return MatchOutcome.MATCHED
        }
        return MatchOutcome.NOT_MATCHED
    }

    private fun commitsMatch(a: String, b: String): Boolean {
        if (!hexPrefixRegex.matches(a) || !hexPrefixRegex.matches(b)) return false
        return a == b || a.startsWith(b) || b.startsWith(a)
    }

    /** Memilih ringkasan sesuai locale aktif; default mengutamakan Bahasa Indonesia. */
    fun localizedSummary(entry: PatchHistoryEntry, languageTag: String): String {
        val isIndonesian = languageTag.startsWith("in", ignoreCase = true) ||
            languageTag.startsWith("id", ignoreCase = true)
        return if (isIndonesian) {
            entry.summary
        } else {
            entry.summaryEn?.takeIf { it.isNotBlank() } ?: entry.summary
        }
    }

    /**
     * Memastikan tautan eksternal opsional hanya memakai HTTPS polos tanpa token atau kredensial.
     */
    fun sanitizeExternalUrl(raw: String?): String? {
        val trimmed = raw?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        if (safeUrlSchemes.none { trimmed.startsWith(it, ignoreCase = true) }) return null
        val lower = trimmed.lowercase()
        if (forbiddenUrlMarkers.any { lower.contains(it) }) return null
        if (trimmed.contains(' ')) return null
        return trimmed
    }
}
