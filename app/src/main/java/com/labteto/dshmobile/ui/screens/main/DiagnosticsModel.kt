package com.labteto.dshmobile.ui.screens.main

import com.labteto.dshmobile.core.wire.RpcResult
import com.labteto.dshmobile.data.SessionStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.*

internal fun JsonObject.field(key: String) = (this[key] as? JsonPrimitive)?.contentOrNull
internal fun JsonObject.facts() = this["fields"] as? JsonObject ?: JsonObject(emptyMap())

internal enum class DiagnosticTab(val label: String) {
    Overview("Ringkasan"), History("Riwayat"), Agents("Agent"), Server("Server")
}

internal enum class DiagnosticGroup(val label: String) {
    All("Semua"), Responses("Jawaban"), Provider("Provider"), Network("Jaringan"), Tools("Alat");

    fun accepts(row: JsonObject): Boolean {
        val kind = row.field("kind")
        val facts = row.facts()
        return when (this) {
            All -> true
            Responses -> kind == "attempt"
            Provider -> listOf("selected", "sent", "reported").any { !facts.field(it).isNullOrBlank() }
            Network -> kind == "dispatch" || (kind != "runtime" &&
                row.field("outcome") in setOf("operational_error", "access_error", "http_response"))
            Tools -> kind == "runtime" || facts.field("tool") != null || row.field("outcome") == "tool_calls"
        }
    }
}

internal fun JsonObject.differentModels() = listOf("selected", "sent", "reported")
    .mapNotNull { facts().field(it)?.trim()?.takeIf(String::isNotEmpty) }.distinct().size > 1

internal fun JsonObject.attention() = field("outcome") in setOf(
    "suspected_refusal", "explicit_refusal", "operational_error", "access_error", "local_denial", "incomplete", "partial"
) || !facts().field("conflict").isNullOrBlank() || differentModels()

internal fun JsonObject.guidance(): String? = when (field("outcome")) {
    "operational_error" -> if (field("kind") == "runtime") "Periksa kode alat dan kondisi host."
        else "Periksa percobaan terakhir sebelum mengirim ulang. Penyebab gangguan belum tentu diketahui."
    "access_error" -> "Periksa hak akses dan konfigurasi provider pada host."
    "local_denial" -> "Periksa izin lokal dan lokasi kerja alat."
    "suspected_refusal", "explicit_refusal" -> "Periksa konteks dan bukti sebelum menandai salah klasifikasi."
    "partial", "incomplete" -> "Periksa langkah terakhir dan bagian yang belum selesai."
    else -> null
}

// Ignore malformed identities before they can become LazyColumn keys or detail requests.
internal fun JsonObject.eventsFor(session: String): List<JsonObject> =
    (get("rows") as? JsonArray).orEmpty().filterIsInstance<JsonObject>().filter {
        !it.field("eventId").isNullOrBlank() && ("sessionId" !in it || it.field("sessionId") == session)
    }.distinctBy { it.field("eventId") }

internal fun JsonObject.matchingEntry(session: String, event: String): JsonObject? =
    (get("entry") as? JsonObject)?.takeIf {
        event.isNotBlank() && it.field("sessionId") == session && it.field("eventId") == event
    }

internal fun JsonObject.remainingDetailMs(inspect: Boolean, elapsed: Long): Long {
    val ttl = field("remainingMs")?.toLongOrNull() ?: if (inspect) 0L else 900_000L
    return (ttl.coerceIn(0L, 900_000L) - elapsed.coerceAtLeast(0L)).coerceAtLeast(0L)
}

internal data class DiagnosticReply(val data: JsonObject? = null, val error: String? = null)

internal class DiagnosticsRepository(private val store: SessionStore, private val host: String) {
    private val client = store.apiForHost(host)
    fun current() = client != null && client === store.apiForHost(host)

    private suspend fun read(endpoint: String, session: String): JsonObject? {
        val api = client ?: return null
        if (!current()) return null
        return try {
            val result = withTimeoutOrNull(5000L) {
                api.call(endpoint, buildJsonObject {
                    if (endpoint.startsWith("session/")) put("sessionId", session)
                }, JsonElement.serializer())
            }
            if (result !is RpcResult.Ok || !current()) return null
            val value = result.value
            val body = if (value is JsonPrimitive && value.isString) Json.parseToJsonElement(value.content) else value
            (body as? JsonObject)?.takeIf { it.forTarget(endpoint, session) }
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (_: Exception) {
            null
        }
    }

    suspend fun snapshot(session: String): Map<String, List<String>> {
        val endpoints = read("host/diagnosticCapabilities", session)?.optionalEndpoints().orEmpty()
        return endpoints.associateWith { endpoint -> read(endpoint, session)?.telemetryRows(endpoint).orEmpty() }
            .takeIf { current() }.orEmpty()
    }

    suspend fun query(session: String, op: String, arg: String): DiagnosticReply {
        val unavailable = DiagnosticReply(error = "Host tidak tersambung atau koneksi berubah.")
        val api = client ?: return unavailable
        if (!current()) return unavailable
        return try {
            val result = withTimeoutOrNull(15_000L) {
                api.call("session/diagnostics", buildJsonObject {
                    put("sessionId", session)
                    put("operation", op)
                    put("argument", arg)
                }, String.serializer())
            } ?: return DiagnosticReply(error = "Batas waktu sinkronisasi terlampaui.")
            if (!current()) return unavailable
            if (result !is RpcResult.Ok) return DiagnosticReply(error = "RPC tidak tersedia atau akses ditolak.")
            val body = Json.parseToJsonElement(result.value).jsonObject
            if (op != "detail" && body.field("mode") == null) return DiagnosticReply(error = "Format respons tidak dikenal.")
            DiagnosticReply(data = body)
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (_: IllegalArgumentException) {
            DiagnosticReply(error = "Format respons tidak dikenal.")
        } catch (_: Exception) {
            DiagnosticReply(error = "Sinkronisasi gagal. Periksa koneksi host.")
        }
    }
}

// Optional v1 telemetry. Probe only on explicit user request and never infer support from a host version.
internal fun JsonObject.optionalEndpoints(): Set<String> {
    if (field("version") != "1") return emptySet()
    val supported = (get("endpoints") as? JsonArray).orEmpty().mapNotNull { (it as? JsonPrimitive)?.contentOrNull }
    return supported.intersect(setOf("host/healthSnapshot", "host/benchmarkSummary", "session/traceSummary", "session/orchestrationStatus"))
}

internal fun JsonObject.forTarget(endpoint: String, session: String): Boolean =
    !endpoint.startsWith("session/") || field("sessionId") == session

internal fun JsonObject.telemetryRows(endpoint: String): List<String> {
    val keys = when (endpoint) {
        "host/healthSnapshot" -> mapOf("sampledAt" to "Waktu sampel", "status" to "Guardian",
            "availableMemoryBytes" to "RAM tersedia", "swapUsedBytes" to "Swap terpakai",
            "memoryPsiSomeAvg10" to "PSI sebagian (%)", "memoryPsiFullAvg10" to "PSI penuh (%)",
            "oomKillDelta" to "OOM", "periodSeconds" to "Interval (s)")
        "session/traceSummary" -> mapOf("traceId" to "Trace", "eventId" to "Event", "phase" to "Fase", "durationMs" to "Durasi (ms)")
        "session/orchestrationStatus" -> mapOf("mode" to "Mode", "activeWorkers" to "Worker aktif",
            "limit" to "Batas", "reasonCode" to "Kode keputusan", "sampledAt" to "Waktu sampel")
        "host/benchmarkSummary" -> mapOf("commit" to "Commit", "timestamp" to "Waktu", "classification" to "Kelas",
            "pairs" to "Pasangan", "pairedP95Ms" to "Selisih P95 (ms)", "signedPeakDeltaBytes" to "Selisih RSS", "verdict" to "Hasil")
        else -> emptyMap()
    }
    return keys.mapNotNull { (key, label) ->
        val raw = field(key)?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
        val display = if (key.endsWith("Bytes")) {
            val bytes = raw.toLongOrNull() ?: return@mapNotNull null
            "%.2f MiB".format(bytes / 1048576.0)
        } else raw.take(80)
        "$label · $display"
    }
}
