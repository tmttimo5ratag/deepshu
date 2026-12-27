package com.labteto.dshmobile.ui.screens.main

import com.labteto.dshmobile.core.wire.RpcError
import com.labteto.dshmobile.core.wire.RpcResult
import com.labteto.dshmobile.core.wire.TransportFailure
import com.labteto.dshmobile.core.wire.TransportFailures
import com.labteto.dshmobile.data.SessionStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.*
import java.util.Locale

internal const val MAX_INSPECT_TTL_MS = 900_000L
internal const val MAX_FRAGMENT_LENGTH = 500
internal const val DEFAULT_DIAGNOSTICS_QUERY_TIMEOUT_MS = 15_000L
internal const val DEFAULT_TELEMETRY_TIMEOUT_MS = 5_000L

internal val ACTIVE_DIAGNOSTIC_MODES: Set<String> = setOf("metadata", "inspect")
internal val KNOWN_DIAGNOSTIC_MODES: Set<String> = setOf(
    "off", "metadata", "inspect", "disabled", "unavailable", "capacity",
)
internal val TELEMETRY_ALLOWLIST: Set<String> = setOf(
    "host/healthSnapshot",
    "host/benchmarkSummary",
    "session/traceSummary",
    "session/orchestrationStatus",
)

/**
 * Informative server fields rendered on the Server card (F-05). This is a strict whitelist:
 * only these keys are ever surfaced from the `host/diagnosticCapabilities` body, so nothing else
 * on the host — credentials, paths, tokens — can reach the UI.
 */
internal val SERVER_FACT_LABELS: Map<String, String> = linkedMapOf(
    "role" to "Peran",
    "isWorker" to "Mode worker",
    "monitoringOnly" to "Hanya pemantauan",
    "spanCount" to "Span",
    "eventCount" to "Event",
    "status" to "Status",
)

internal const val MAX_SERVER_FACT_LENGTH = 80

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

internal enum class MetadataFieldType { TEXT, INTEGER, BOOLEAN }

internal data class MetadataFieldSpec(
    val key: String,
    val type: MetadataFieldType,
    val maxLength: Int,
)

/**
 * Evidence-backed allowlist of metadata keys rendered in detail and comparison views.
 * Sources: DiagnosticsModel.kt, DiagnosticsSheet.kt, and dshu-diagnostics-runtime.expected.e2e.ts.
 */
internal val ALLOWED_METADATA_FIELDS: Map<String, MetadataFieldSpec> = listOf(
    MetadataFieldSpec("selected", MetadataFieldType.TEXT, 120),
    MetadataFieldSpec("sent", MetadataFieldType.TEXT, 120),
    MetadataFieldSpec("reported", MetadataFieldType.TEXT, 120),
    MetadataFieldSpec("adapterModel", MetadataFieldType.TEXT, 120),
    MetadataFieldSpec("capture", MetadataFieldType.TEXT, 64),
    MetadataFieldSpec("httpStatus", MetadataFieldType.INTEGER, 16),
    MetadataFieldSpec("conflict", MetadataFieldType.TEXT, 80),
    MetadataFieldSpec("origin", MetadataFieldType.TEXT, 40),
    MetadataFieldSpec("tool", MetadataFieldType.TEXT, 80),
    MetadataFieldSpec("attempt", MetadataFieldType.INTEGER, 16),
    MetadataFieldSpec("code", MetadataFieldType.TEXT, 64),
    MetadataFieldSpec("errno", MetadataFieldType.INTEGER, 16),
    MetadataFieldSpec("syscall", MetadataFieldType.TEXT, 64),
    MetadataFieldSpec("contextWindowLimited", MetadataFieldType.BOOLEAN, 8),
).associateBy { it.key }

internal fun sanitizeSingleLine(value: String, maxLength: Int): String? {
    if (maxLength <= 0) return null
    val cleaned = buildString(value.length.coerceAtMost(maxLength + 16)) {
        for (ch in value) {
            when {
                ch == '\n' || ch == '\r' || ch == '\t' -> append(' ')
                ch.isISOControl() -> Unit
                else -> append(ch)
            }
        }
    }.trim()
    if (cleaned.isEmpty()) return null
    return if (cleaned.length <= maxLength) cleaned
    else if (maxLength == 1) "…"
    else cleaned.take(maxLength - 1) + "…"
}

internal fun sanitizeFragmentText(value: String?, maxLength: Int = MAX_FRAGMENT_LENGTH): String? {
    val raw = value ?: return null
    val cleaned = buildString(raw.length.coerceAtMost(maxLength + 16)) {
        for (ch in raw) {
            when {
                ch == '\n' || ch == '\t' -> append(ch)
                ch == '\r' -> Unit
                ch.isISOControl() -> Unit
                else -> append(ch)
            }
        }
    }.trim()
    if (cleaned.isEmpty()) return null
    return if (cleaned.length <= maxLength) cleaned
    else if (maxLength == 1) "…"
    else cleaned.take(maxLength - 1) + "…"
}

internal fun sanitizeMetadataFields(raw: JsonObject): Map<String, String> {
    val out = LinkedHashMap<String, String>()
    for ((key, spec) in ALLOWED_METADATA_FIELDS) {
        val primitive = raw[key] as? JsonPrimitive ?: continue
        if (primitive.isString != (spec.type == MetadataFieldType.TEXT)) continue
        val formatted = when (spec.type) {
            MetadataFieldType.TEXT -> {
                val text = primitive.contentOrNull ?: continue
                sanitizeSingleLine(text, spec.maxLength)
            }
            MetadataFieldType.INTEGER -> {
                val number = primitive.contentOrNull?.trim()?.toLongOrNull() ?: continue
                number.toString().takeIf { it.length <= spec.maxLength }
            }
            MetadataFieldType.BOOLEAN -> {
                val flag = primitive.booleanOrNull ?: continue
                flag.toString()
            }
        } ?: continue
        out[key] = formatted
    }
    return out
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

// Ignore malformed identities and rows carried under an explicitly inactive diagnostic mode.
internal fun JsonObject.eventsFor(session: String): List<JsonObject> {
    val pageMode = field("mode")
    if (pageMode != null && pageMode !in ACTIVE_DIAGNOSTIC_MODES) return emptyList()
    return (get("rows") as? JsonArray).orEmpty().filterIsInstance<JsonObject>().filter {
        !it.field("eventId").isNullOrBlank() && ("sessionId" !in it || it.field("sessionId") == session)
    }.distinctBy { it.field("eventId") }.mapNotNull { row ->
        val event = (row["eventId"] as? JsonPrimitive)?.takeIf { it.isString }?.content
            ?.takeIf { it.length <= 256 && it.none(Char::isISOControl) } ?: return@mapNotNull null
        val metadata = sanitizeMetadataFields(row.facts())
        buildJsonObject {
            put("eventId", event)
            put("sessionId", session)
            row.field("seq")?.toLongOrNull()?.let { put("seq", it) }
            for (key in listOf("kind", "outcome", "at", "stepId")) {
                val value = (row[key] as? JsonPrimitive)?.takeIf { it.isString } ?: continue
                sanitizeSingleLine(value.content, 64)?.let { put(key, it) }
            }
            put("fields", buildJsonObject {
                for ((key, value) in metadata) put(key, value)
            })
        }
    }
}

internal fun JsonObject.matchingEntry(session: String, event: String): JsonObject? =
    (get("entry") as? JsonObject)?.takeIf {
        event.isNotBlank() && it.field("sessionId") == session && it.field("eventId") == event
    }

/**
 * Remaining local display lifetime for inspect fragments only.
 * Non-inspect modes never receive a fallback fragment TTL, and inspect responses without a
 * positive numeric remainingMs expire immediately.
 */
internal fun JsonObject.remainingDetailMs(inspect: Boolean, elapsed: Long): Long {
    if (!inspect) return 0L
    val primitive = this["remainingMs"] as? JsonPrimitive ?: return 0L
    if (primitive.isString) return 0L
    val ttl = primitive.contentOrNull?.trim()?.toLongOrNull() ?: return 0L
    if (ttl <= 0L) return 0L
    return (ttl.coerceAtMost(MAX_INSPECT_TTL_MS) - elapsed.coerceAtLeast(0L)).coerceAtLeast(0L)
}

/** Sanitized metadata-only snapshot for a single diagnostic event. Never retains inspect fragments. */
internal data class DiagnosticDetailMetadata(
    val sessionId: String,
    val eventId: String,
    val kind: String?,
    val outcome: String?,
    val at: String?,
    val stepId: String?,
    val fields: Map<String, String>,
) {
    fun field(key: String): String? = fields[key]

    fun differentModels(): Boolean = listOf("selected", "sent", "reported")
        .mapNotNull { fields[it]?.trim()?.takeIf(String::isNotEmpty) }.distinct().size > 1

    fun guidance(): String? = when (outcome) {
        "operational_error" -> if (kind == "runtime") "Periksa kode alat dan kondisi host."
            else "Periksa percobaan terakhir sebelum mengirim ulang. Penyebab gangguan belum tentu diketahui."
        "access_error" -> "Periksa hak akses dan konfigurasi provider pada host."
        "local_denial" -> "Periksa izin lokal dan lokasi kerja alat."
        "suspected_refusal", "explicit_refusal" -> "Periksa konteks dan bukti sebelum menandai salah klasifikasi."
        "partial", "incomplete" -> "Periksa langkah terakhir dan bagian yang belum selesai."
        else -> null
    }
}

/** Ephemeral redacted fragments allowed only during a valid, non-expired inspect window. */
internal data class InspectFragments(
    val instructions: String?,
    val adapterSystem: String?,
    val responseHints: String?,
) {
    val hasAny: Boolean get() = instructions != null || adapterSystem != null || responseHints != null
}

internal data class ResolvedDetail(
    val metadata: DiagnosticDetailMetadata,
    val fragments: InspectFragments?,
    val fragmentTtlMs: Long,
)

/**
 * Separates safe metadata from ephemeral inspect fragments, rejecting target mismatches or
 * explicit mode contradictions while remaining compatible with detail payloads that omit `mode`.
 */
internal fun JsonObject.resolveDetail(
    session: String,
    event: String,
    activeMode: String?,
    elapsedMs: Long,
): ResolvedDetail? {
    if (activeMode !in ACTIVE_DIAGNOSTIC_MODES) return null
    val responseMode = field("mode")
    if ("mode" in this) {
        if (responseMode !in ACTIVE_DIAGNOSTIC_MODES) return null
        if (responseMode != activeMode) return null
    }
    val entry = matchingEntry(session, event) ?: return null
    val metadata = DiagnosticDetailMetadata(
        sessionId = session,
        eventId = event,
        kind = entry.field("kind")?.let { sanitizeSingleLine(it, 40) },
        outcome = entry.field("outcome")?.let { sanitizeSingleLine(it, 64) },
        at = entry.field("at")?.let { sanitizeSingleLine(it, 40) },
        stepId = entry.field("stepId")?.let { sanitizeSingleLine(it, 64) },
        fields = sanitizeMetadataFields(entry.facts()),
    )
    val inspectActive = activeMode == "inspect" && (responseMode == null || responseMode == "inspect")
    val ttlMs = remainingDetailMs(inspectActive, elapsedMs)
    val rawDetail = entry["detail"] as? JsonObject
    val fragments = if (inspectActive && ttlMs > 0L && rawDetail != null) {
        InspectFragments(
            instructions = sanitizeFragmentText(rawDetail.field("instructions")),
            adapterSystem = sanitizeFragmentText(rawDetail.field("adapterSystem")),
            responseHints = sanitizeFragmentText(rawDetail.field("responseHints")),
        ).takeIf { it.hasAny }
    } else {
        null
    }
    return ResolvedDetail(
        metadata = metadata,
        fragments = fragments,
        fragmentTtlMs = if (fragments != null) ttlMs else 0L,
    )
}

internal enum class DiagnosticErrorKind {
    HOST_CHANGED,
    LOCAL_TIMEOUT,
    ACCESS_DENIED,
    UNSUPPORTED_CAPABILITY,
    TRANSPORT_DNS,
    TRANSPORT_TLS,
    TRANSPORT_PIN_MISMATCH,
    TRANSPORT_REFUSED,
    TRANSPORT_TIMEOUT,
    TRANSPORT_UNREACHABLE,
    TRANSPORT_RATE_LIMITED,
    TRANSPORT_UPSTREAM_DOWN,
    TRANSPORT_GENERIC,
    MALFORMED_RESPONSE,
    EMPTY_DATA,
    UNKNOWN,
}

internal data class DiagnosticError(
    val kind: DiagnosticErrorKind,
    val message: String,
)

internal fun classifyRpcError(error: RpcError): DiagnosticError {
    val transport = TransportFailures.of(error)
    val code = error.code.lowercase(Locale.US)
    return when {
        code == "host-changed" -> DiagnosticError(
            DiagnosticErrorKind.HOST_CHANGED,
            "Host tidak tersambung atau koneksi berubah.",
        )
        transport == TransportFailure.DNS -> DiagnosticError(
            DiagnosticErrorKind.TRANSPORT_DNS,
            "Nama host tidak dapat diselesaikan. Periksa alamat host atau DNS.",
        )
        transport == TransportFailure.CERTIFICATE_PIN -> DiagnosticError(
            DiagnosticErrorKind.TRANSPORT_PIN_MISMATCH,
            "Sertifikat host berubah dari kunci yang disematkan. Lakukan pairing ulang.",
        )
        transport == TransportFailure.TLS -> DiagnosticError(
            DiagnosticErrorKind.TRANSPORT_TLS,
            "Koneksi TLS gagal. Periksa sertifikat atau skema HTTPS host.",
        )
        transport == TransportFailure.REFUSED -> DiagnosticError(
            DiagnosticErrorKind.TRANSPORT_REFUSED,
            "Koneksi ditolak host. Pastikan layanan DeepSHU berjalan pada port tujuan.",
        )
        transport == TransportFailure.TIMEOUT -> DiagnosticError(
            DiagnosticErrorKind.TRANSPORT_TIMEOUT,
            "Koneksi ke host melewati batas waktu jaringan. Periksa jaringan atau firewall.",
        )
        transport == TransportFailure.UNREACHABLE -> DiagnosticError(
            DiagnosticErrorKind.TRANSPORT_UNREACHABLE,
            "Host tidak terjangkau dari jaringan saat ini.",
        )
        transport == TransportFailure.RATE_LIMITED -> DiagnosticError(
            DiagnosticErrorKind.TRANSPORT_RATE_LIMITED,
            "Permintaan dibatasi sementara oleh relay. Tunggu sebentar lalu coba lagi.",
        )
        transport == TransportFailure.UPSTREAM_DOWN -> DiagnosticError(
            DiagnosticErrorKind.TRANSPORT_UPSTREAM_DOWN,
            "Proxy aktif tetapi host di belakangnya sedang tidak merespons. Coba sambungkan ulang.",
        )
        transport == TransportFailure.UNAUTHENTICATED || code == "unauthenticated" -> DiagnosticError(
            DiagnosticErrorKind.ACCESS_DENIED,
            "Sesi belum terautentikasi pada host. Lakukan pairing atau masuk ulang.",
        )
        transport == TransportFailure.TRUST_FENCE || code == "forbidden" ||
            code == "permission-denied" || code == "remote-access/denied" -> DiagnosticError(
            DiagnosticErrorKind.ACCESS_DENIED,
            "Akses ditolak oleh kebijakan host.",
        )
        transport == TransportFailure.NOT_FOUND || code == "capability-unavailable" ||
            code == "gateway/invocation-unavailable" || code == "gateway/definition-unavailable" -> DiagnosticError(
            DiagnosticErrorKind.UNSUPPORTED_CAPABILITY,
            "Fitur atau endpoint ini tidak didukung pada host.",
        )
        transport == TransportFailure.NOT_A_HARNESS -> DiagnosticError(
            DiagnosticErrorKind.MALFORMED_RESPONSE,
            "Respons host tidak sesuai format protokol DeepSHU.",
        )
        transport == TransportFailure.TOO_LARGE || transport == TransportFailure.OTHER -> DiagnosticError(
            DiagnosticErrorKind.TRANSPORT_GENERIC,
            "Gangguan transport saat menghubungi host. Periksa koneksi lalu coba lagi.",
        )
        else -> DiagnosticError(
            DiagnosticErrorKind.UNKNOWN,
            "Permintaan gagal dengan kondisi tidak dikenal. Muat ulang dan periksa status host.",
        )
    }
}

internal data class DiagnosticReply(
    val data: JsonObject? = null,
    val error: String? = null,
    val errorDetail: DiagnosticError? = null,
) {
    companion object {
        fun failure(detail: DiagnosticError) = DiagnosticReply(
            data = null,
            error = detail.message,
            errorDetail = detail,
        )
    }
}

internal sealed class TelemetryEndpointResult {
    data class Loaded(val rows: List<String>, val stale: Boolean = false) : TelemetryEndpointResult()
    data object Empty : TelemetryEndpointResult()
    data object Disabled : TelemetryEndpointResult()
    data object Unavailable : TelemetryEndpointResult()
    data object Unsupported : TelemetryEndpointResult()
    data class Failed(val error: DiagnosticError) : TelemetryEndpointResult()
}

internal data class TelemetrySnapshotResult(
    val capabilitiesError: DiagnosticError? = null,
    val capabilitiesConfirmedEmpty: Boolean = false,
    val serverFacts: List<Pair<String, String>> = emptyList(),
    val endpoints: Map<String, TelemetryEndpointResult> = emptyMap(),
)

internal interface DiagnosticsRpcGateway {
    fun isCurrent(): Boolean
    suspend fun callDiagnostics(session: String, operation: String, argument: String): RpcResult<String>
    suspend fun callTelemetry(endpoint: String, session: String): RpcResult<JsonElement>
}

internal class SessionDiagnosticsGateway(
    private val store: SessionStore,
    private val host: String,
) : DiagnosticsRpcGateway {
    private val client = store.apiForHost(host)

    override fun isCurrent(): Boolean = client != null && client === store.apiForHost(host)

    override suspend fun callDiagnostics(session: String, operation: String, argument: String): RpcResult<String> {
        val api = client ?: return RpcResult.Err(RpcError("host-changed", "disconnected"))
        if (!isCurrent()) return RpcResult.Err(RpcError("host-changed", "changed"))
        return api.call("session/diagnostics", buildJsonObject {
            put("sessionId", session)
            put("operation", operation)
            put("argument", argument)
        }, String.serializer())
    }

    override suspend fun callTelemetry(endpoint: String, session: String): RpcResult<JsonElement> {
        val api = client ?: return RpcResult.Err(RpcError("host-changed", "disconnected"))
        if (!isCurrent()) return RpcResult.Err(RpcError("host-changed", "changed"))
        return api.call(endpoint, buildJsonObject {
            if (endpoint.startsWith("session/")) put("sessionId", session)
        }, JsonElement.serializer())
    }
}

internal class DiagnosticsRepository(
    private val gateway: DiagnosticsRpcGateway,
    private val queryTimeoutMs: Long = DEFAULT_DIAGNOSTICS_QUERY_TIMEOUT_MS,
    private val telemetryTimeoutMs: Long = DEFAULT_TELEMETRY_TIMEOUT_MS,
) {
    constructor(store: SessionStore, host: String) : this(SessionDiagnosticsGateway(store, host))

    fun current(): Boolean = gateway.isCurrent()

    private sealed class ReadOutcome {
        data class Ok(val body: JsonObject) : ReadOutcome()
        data class Err(val error: DiagnosticError) : ReadOutcome()
    }

    private suspend fun readEndpoint(endpoint: String, session: String): ReadOutcome {
        val hostChanged = DiagnosticError(
            DiagnosticErrorKind.HOST_CHANGED,
            "Host tidak tersambung atau koneksi berubah.",
        )
        if (!current()) return ReadOutcome.Err(hostChanged)
        return try {
            val result = withTimeoutOrNull(telemetryTimeoutMs) {
                gateway.callTelemetry(endpoint, session)
            } ?: return ReadOutcome.Err(
                DiagnosticError(
                    DiagnosticErrorKind.LOCAL_TIMEOUT,
                    "Batas waktu tunggu lokal terlampaui saat membaca endpoint ini.",
                ),
            )
            if (!current()) return ReadOutcome.Err(hostChanged)
            when (result) {
                is RpcResult.Err -> ReadOutcome.Err(classifyRpcError(result.error))
                is RpcResult.Ok -> {
                    val value = result.value
                    val parsed = if (value is JsonPrimitive && value.isString) {
                        Json.parseToJsonElement(value.content)
                    } else {
                        value
                    }
                    val obj = parsed as? JsonObject ?: return ReadOutcome.Err(
                        DiagnosticError(
                            DiagnosticErrorKind.MALFORMED_RESPONSE,
                            "Format respons telemetri tidak valid.",
                        ),
                    )
                    if (!obj.forTarget(endpoint, session)) {
                        return ReadOutcome.Err(
                            DiagnosticError(
                                DiagnosticErrorKind.MALFORMED_RESPONSE,
                                "Data telemetri tidak cocok dengan sesi aktif.",
                            ),
                        )
                    }
                    ReadOutcome.Ok(obj)
                }
            }
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (_: IllegalArgumentException) {
            ReadOutcome.Err(
                DiagnosticError(
                    DiagnosticErrorKind.MALFORMED_RESPONSE,
                    "Format respons telemetri tidak valid.",
                ),
            )
        } catch (_: Exception) {
            ReadOutcome.Err(
                DiagnosticError(
                    DiagnosticErrorKind.UNKNOWN,
                    "Gagal membaca telemetri karena kondisi tidak dikenal.",
                ),
            )
        }
    }

    suspend fun snapshot(session: String): TelemetrySnapshotResult {
        val hostChanged = DiagnosticError(
            DiagnosticErrorKind.HOST_CHANGED,
            "Host tidak tersambung atau koneksi berubah.",
        )
        val capsOutcome = readEndpoint("host/diagnosticCapabilities", session)
        val capsBody = when (capsOutcome) {
            is ReadOutcome.Err -> return TelemetrySnapshotResult(capabilitiesError = capsOutcome.error)
            is ReadOutcome.Ok -> capsOutcome.body
        }
        if (capsBody.field("version") != "1" || capsBody["endpoints"] !is JsonArray) {
            return TelemetrySnapshotResult(
                capabilitiesError = DiagnosticError(
                    DiagnosticErrorKind.MALFORMED_RESPONSE,
                    "Format kapabilitas telemetri host tidak valid.",
                ),
            )
        }
        if ("endpointStates" in capsBody && capsBody["endpointStates"] !is JsonObject) {
            return TelemetrySnapshotResult(
                capabilitiesError = DiagnosticError(
                    DiagnosticErrorKind.MALFORMED_RESPONSE,
                    "Format kapabilitas telemetri host tidak valid.",
                ),
            )
        }
        val supported = capsBody.optionalEndpoints()
        val states = capsBody.endpointStatesMap()
        val hasNonUnsupportedState = states.values.any { it != "unsupported" }
        val serverFacts = capsBody.informativeServerFacts()
        if (supported.isEmpty() && !hasNonUnsupportedState) {
            return TelemetrySnapshotResult(
                capabilitiesConfirmedEmpty = true,
                serverFacts = serverFacts,
                endpoints = TELEMETRY_ALLOWLIST.associateWith { TelemetryEndpointResult.Unsupported },
            )
        }
        val results = LinkedHashMap<String, TelemetryEndpointResult>()
        for (endpoint in TELEMETRY_ALLOWLIST) {
            if (endpoint !in supported) {
                results[endpoint] = when (states[endpoint]) {
                    "disabled" -> TelemetryEndpointResult.Disabled
                    "unavailable" -> TelemetryEndpointResult.Unavailable
                    "error" -> TelemetryEndpointResult.Failed(
                        DiagnosticError(
                            DiagnosticErrorKind.UNKNOWN,
                            "Sumber data telemetri pada host mengalami gangguan.",
                        ),
                    )
                    else -> TelemetryEndpointResult.Unsupported
                }
                continue
            }
            if (!current()) return TelemetrySnapshotResult(capabilitiesError = hostChanged)
            results[endpoint] = when (val outcome = readEndpoint(endpoint, session)) {
                is ReadOutcome.Err -> TelemetryEndpointResult.Failed(outcome.error)
                is ReadOutcome.Ok -> outcome.body.toTelemetryEndpointResult(endpoint)
            }
        }
        if (!current()) return TelemetrySnapshotResult(capabilitiesError = hostChanged)
        return TelemetrySnapshotResult(serverFacts = serverFacts, endpoints = results)
    }

    suspend fun query(session: String, op: String, arg: String): DiagnosticReply {
        val hostChanged = DiagnosticError(
            DiagnosticErrorKind.HOST_CHANGED,
            "Host tidak tersambung atau koneksi berubah.",
        )
        if (!current()) return DiagnosticReply.failure(hostChanged)
        return try {
            val result = withTimeoutOrNull(queryTimeoutMs) {
                gateway.callDiagnostics(session, op, arg)
            } ?: return DiagnosticReply.failure(
                DiagnosticError(
                    DiagnosticErrorKind.LOCAL_TIMEOUT,
                    "Batas waktu tunggu lokal terlampaui. Periksa respons host lalu muat ulang.",
                ),
            )
            if (!current()) return DiagnosticReply.failure(hostChanged)
            when (result) {
                is RpcResult.Err -> DiagnosticReply.failure(classifyRpcError(result.error))
                is RpcResult.Ok -> {
                    val parsed = Json.parseToJsonElement(result.value)
                    val body = parsed as? JsonObject ?: return DiagnosticReply.failure(
                        DiagnosticError(
                            DiagnosticErrorKind.MALFORMED_RESPONSE,
                            "Format respons diagnostik tidak dikenal.",
                        ),
                    )
                    val responseMode = body.field("mode")
                    if (op != "detail" && responseMode == null) {
                        return DiagnosticReply.failure(
                            DiagnosticError(
                                DiagnosticErrorKind.MALFORMED_RESPONSE,
                                "Format respons diagnostik tidak dikenal.",
                            ),
                        )
                    }
                    if (responseMode != null && responseMode !in KNOWN_DIAGNOSTIC_MODES) {
                        return DiagnosticReply.failure(
                            DiagnosticError(
                                DiagnosticErrorKind.MALFORMED_RESPONSE,
                                "Mode diagnostik pada respons tidak dikenal.",
                            ),
                        )
                    }
                    DiagnosticReply(data = body)
                }
            }
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (_: IllegalArgumentException) {
            DiagnosticReply.failure(
                DiagnosticError(
                    DiagnosticErrorKind.MALFORMED_RESPONSE,
                    "Format respons diagnostik tidak dikenal.",
                ),
            )
        } catch (_: Exception) {
            DiagnosticReply.failure(
                DiagnosticError(
                    DiagnosticErrorKind.UNKNOWN,
                    "Sinkronisasi gagal karena kondisi tidak dikenal. Periksa koneksi host.",
                ),
            )
        }
    }
}

internal val KNOWN_CAPABILITY_STATES: Set<String> = setOf(
    "available", "disabled", "unsupported", "unavailable", "stale", "error",
)

// Optional v1 telemetry. Probe only on explicit user request and never infer support from a host version.
internal fun JsonObject.optionalEndpoints(): Set<String> {
    if (field("version") != "1") return emptySet()
    val supported = (get("endpoints") as? JsonArray).orEmpty().mapNotNull { (it as? JsonPrimitive)?.contentOrNull }
    return supported.intersect(TELEMETRY_ALLOWLIST)
}

internal fun JsonObject.endpointStatesMap(): Map<String, String> {
    val raw = get("endpointStates") as? JsonObject ?: return emptyMap()
    val out = LinkedHashMap<String, String>()
    for (endpoint in TELEMETRY_ALLOWLIST) {
        val value = raw.field(endpoint)?.trim()?.lowercase(Locale.US) ?: continue
        if (value in KNOWN_CAPABILITY_STATES) out[endpoint] = value
    }
    return out
}

/**
 * F-05: informatif server fields read from the `host/diagnosticCapabilities` body.
 *
 * Values may be strings, numbers, or booleans; `field()` renders each as a short string. The
 * `fields` object wins, with the body root as fallback (some hosts keep the facts nested under
 * `fields`). Only [SERVER_FACT_LABELS] keys are ever read, so no secret can leak.
 */
internal fun JsonObject.informativeServerFacts(): List<Pair<String, String>> {
    val fields = facts()
    val out = ArrayList<Pair<String, String>>(SERVER_FACT_LABELS.size)
    for ((key, label) in SERVER_FACT_LABELS) {
        val raw = (fields.field(key) ?: field(key))?.trim()?.takeIf { it.isNotEmpty() } ?: continue
        val formatted = sanitizeSingleLine(raw, MAX_SERVER_FACT_LENGTH) ?: continue
        out += label to formatted
    }
    return out
}

internal fun JsonObject.booleanField(key: String): Boolean? =
    (this[key] as? JsonPrimitive)?.takeIf { !it.isString }?.booleanOrNull

internal fun JsonObject.nonNegativeLongField(key: String): Long? =
    (this[key] as? JsonPrimitive)?.takeIf { !it.isString }?.contentOrNull?.trim()?.toLongOrNull()?.takeIf { it >= 0L }

/** Map only known safe backend reason codes to localized copy; never expose raw reason text. */
internal fun sanitizeTelemetryReason(raw: String?): String? = when (raw?.trim()?.lowercase(Locale.US)) {
    "telemetry-disabled" -> "Telemetri dinonaktifkan oleh operator host."
    "disabled", "not-configured", "no-file", "shutdown", "write-error" -> "Kolektor belum aktif pada host."
    "guardian-not-configured" -> "SHU Guardian belum dikonfigurasi pada host."
    "guardian-state-missing" -> "Data SHU Guardian belum ditemukan pada host."
    "guardian-schema-invalid", "guardian-state-invalid-json", "guardian-state-not-an-object",
    "guardian-state-not-a-file", "guardian-state-oversize", "guardian-state-invalid-path",
    "guardian-state-read-failed" -> "Data SHU Guardian pada host tidak valid atau gagal dibaca."
    "benchmark-summary-not-configured" -> "Laporan performa belum dikonfigurasi pada host."
    "benchmark-summary-missing" -> "Artefak laporan performa belum ditemukan pada host."
    "benchmark-pairs-invalid", "benchmark-schema-invalid", "benchmark-summary-invalid-json",
    "benchmark-summary-not-an-object", "benchmark-summary-not-a-file",
    "benchmark-summary-oversize", "benchmark-summary-invalid-path",
    "benchmark-summary-read-failed" -> "Artefak laporan performa pada host tidak valid atau gagal dibaca."
    "session-not-found" -> "Sesi tidak ditemukan pada host."
    "session-observation-failed" -> "Gagal membaca metadata sesi pada host."
    else -> null
}

private val STALE_SUFFIX_REGEX = Regex("""(\s*\(stale\))+""", RegexOption.IGNORE_CASE)

private fun normalizeStaleSuffix(value: String, appendIfMissing: Boolean): String {
    val cleaned = value.replace(STALE_SUFFIX_REGEX, "").trim()
    if (!appendIfMissing) return cleaned
    return if (cleaned.isEmpty()) "(stale)" else "$cleaned (stale)"
}

internal fun JsonObject.toTelemetryEndpointResult(endpoint: String): TelemetryEndpointResult {
    val stateValue = field("state")?.trim()?.lowercase(Locale.US)
    val safeReason = sanitizeTelemetryReason(field("reason"))
    return when (stateValue) {
        "disabled" -> TelemetryEndpointResult.Disabled
        "unavailable" -> TelemetryEndpointResult.Unavailable
        "empty" -> TelemetryEndpointResult.Empty
        "error" -> TelemetryEndpointResult.Failed(
            DiagnosticError(
                DiagnosticErrorKind.UNKNOWN,
                safeReason ?: "Sumber data telemetri pada host mengalami gangguan.",
            ),
        )
        "ok", "stale", null -> {
            val isStale = stateValue == "stale" ||
                booleanField("stale") == true ||
                (field("status")?.contains("(stale)", ignoreCase = true) == true) ||
                (field("classification")?.contains("(stale)", ignoreCase = true) == true)
            val rows = telemetryRows(endpoint, isStale)
            if (rows.isEmpty()) TelemetryEndpointResult.Empty
            else TelemetryEndpointResult.Loaded(rows, stale = isStale)
        }
        else -> TelemetryEndpointResult.Failed(
            DiagnosticError(
                DiagnosticErrorKind.MALFORMED_RESPONSE,
                "Status telemetri host tidak dikenal.",
            ),
        )
    }
}

internal fun JsonObject.forTarget(endpoint: String, session: String): Boolean =
    !endpoint.startsWith("session/") || field("sessionId") == session

internal fun JsonObject.telemetryRows(endpoint: String, markStale: Boolean = false): List<String> {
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
    var hasStaleLabel = false
    val rows = ArrayList<String>()
    for ((key, label) in keys) {
        val raw = field(key)?.takeIf { it.isNotBlank() } ?: continue
        val display = if (key.endsWith("Bytes")) {
            val bytes = raw.toLongOrNull() ?: continue
            "%.2f MiB".format(Locale.US, bytes / 1048576.0)
        } else {
            val sanitized = sanitizeSingleLine(raw, 80) ?: continue
            if (markStale && (key == "status" || key == "classification")) {
                hasStaleLabel = true
                normalizeStaleSuffix(sanitized, appendIfMissing = true)
            } else if (sanitized.contains("(stale)", ignoreCase = true)) {
                hasStaleLabel = true
                normalizeStaleSuffix(sanitized, appendIfMissing = true)
            } else {
                sanitized
            }
        }
        rows += "$label · $display"
    }
    if (markStale) {
        if (!hasStaleLabel) rows.add(0, "Kesegaran · Data kedaluwarsa (stale)")
        nonNegativeLongField("ageSeconds")?.let { age ->
            rows += "Umur data · $age dtk"
        }
    }
    return rows
}
