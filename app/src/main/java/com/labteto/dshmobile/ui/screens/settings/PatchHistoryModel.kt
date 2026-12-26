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

/** Hasil pembacaan offline [PatchHistoryCatalog] yang dipetakan terhadap versi APK terpasang. */
sealed interface PatchHistoryLoadState {
    /** Data berhasil dibaca dan dipisahkan antara versi terpasang vs versi lain. */
    data class Loaded(
        val installedVersionName: String,
        val installedVersionCode: Int,
        val currentEntries: List<PatchHistoryEntry>,
        val otherEntries: List<PatchHistoryEntry>,
        val releasesUrl: String?,
        val sourceOfTruth: String,
    ) : PatchHistoryLoadState

    /** File catatan tidak ditemukan di asset atau tidak dapat dibaca. */
    data object Missing : PatchHistoryLoadState

    /** Isi file catatan rusak, versi skema tidak didukung, atau status/tahap tidak valid. */
    data class Invalid(val reason: String) : PatchHistoryLoadState
}

object PatchHistoryParser {
    const val ASSET_PATH = "patch_history.json"
    const val SUPPORTED_SCHEMA_VERSION = 1

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = false
    }

    private val safeUrlSchemes = setOf("https://")
    private val forbiddenUrlMarkers = listOf("token=", "access_token=", "auth=", "key=", "secret=", "@")

    /**
     * Mem-parse JSON offline dan memisahkan catatan untuk versi terpasang dari catatan versi lain.
     * Catatan versi berbeda tidak pernah dimasukkan ke [PatchHistoryLoadState.Loaded.currentEntries].
     */
    fun loadFromJson(
        rawJson: String?,
        installedVersionName: String,
        installedVersionCode: Int,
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
        for (entry in catalog.entries) {
            if (entry.id.isBlank() || entry.version.isBlank() || entry.date.isBlank() || entry.summary.isBlank()) {
                return PatchHistoryLoadState.Invalid("Entri memiliki field wajib yang kosong: ${entry.id}")
            }
            if (PatchHistoryStatus.fromWire(entry.status) == null) {
                return PatchHistoryLoadState.Invalid("Status tidak valid pada ${entry.id}: ${entry.status}")
            }
            if (PatchHistoryStage.fromWire(entry.stage) == null) {
                return PatchHistoryLoadState.Invalid("Tahap tidak valid pada ${entry.id}: ${entry.stage}")
            }
        }
        val (current, others) = catalog.entries.partition { entry ->
            matchesInstalledVersion(entry, installedVersionName, installedVersionCode)
        }
        return PatchHistoryLoadState.Loaded(
            installedVersionName = installedVersionName,
            installedVersionCode = installedVersionCode,
            currentEntries = current,
            otherEntries = others,
            releasesUrl = sanitizeExternalUrl(catalog.releasesUrl),
            sourceOfTruth = catalog.sourceOfTruth.ifBlank { "CHANGELOG.md" },
        )
    }

    /** Menentukan apakah suatu entri benar-benar milik versi APK yang sedang terpasang. */
    fun matchesInstalledVersion(
        entry: PatchHistoryEntry,
        installedVersionName: String,
        installedVersionCode: Int,
    ): Boolean {
        if (entry.version.trim() != installedVersionName.trim()) return false
        val code = entry.versionCode ?: return true
        return code == installedVersionCode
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
