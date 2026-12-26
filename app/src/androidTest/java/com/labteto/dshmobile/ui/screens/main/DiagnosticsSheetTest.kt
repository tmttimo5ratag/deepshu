package com.labteto.dshmobile.ui.screens.main

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import com.labteto.dshmobile.core.wire.RpcError
import com.labteto.dshmobile.core.wire.RpcResult
import com.labteto.dshmobile.core.wire.TransportFailure
import com.labteto.dshmobile.core.wire.TransportFailures
import com.labteto.dshmobile.ui.theme.DshTheme
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class DiagnosticsSheetTest {
    @get:Rule val compose = createComposeRule()

    private fun visible(label: String) = compose.onNodeWithText(label).also {
        compose.onNode(hasScrollToIndexAction()).performScrollToNode(hasText(label))
        it.performScrollTo().assertIsDisplayed()
    }

    private fun body(text: String): JsonObject = Json.parseToJsonElement(text).jsonObject

    private class FakeUiGateway(
        var onDiagnostics: suspend (session: String, op: String, arg: String) -> RpcResult<String> = { _, _, _ ->
            RpcResult.Ok("""{"mode":"off","rows":[]}""")
        },
        var onTelemetry: suspend (endpoint: String, session: String) -> RpcResult<JsonElement> = { _, _ ->
            RpcResult.Ok(JsonObject(emptyMap()))
        },
    ) : DiagnosticsRpcGateway {
        val calls = mutableListOf<String>()
        override fun isCurrent(): Boolean = true
        override suspend fun callDiagnostics(session: String, operation: String, argument: String): RpcResult<String> {
            calls.add(operation)
            return onDiagnostics(session, operation, argument)
        }
        override suspend fun callTelemetry(endpoint: String, session: String): RpcResult<JsonElement> =
            onTelemetry(endpoint, session)
    }

    @Test
    fun metadataDetailHidesCanaryFragmentsAndUnknownFields() {
        val canaryFragment = "CANARY_UI_FRAGMENT_A01"
        val canaryField = "CANARY_UI_UNKNOWN_A07"
        val gateway = FakeUiGateway(
            onDiagnostics = { _, op, _ ->
                when (op) {
                    "list" -> RpcResult.Ok(
                        """{"mode":"metadata","allowInspect":true,"rows":[{"eventId":"ev-1","sessionId":"S1","kind":"attempt","outcome":"completed"}]}""",
                    )
                    "detail" -> RpcResult.Ok(
                        """{
                            "entry": {
                                "sessionId": "S1",
                                "eventId": "ev-1",
                                "kind": "attempt",
                                "outcome": "completed",
                                "at": "2026-12-22T01:00:00Z",
                                "fields": {"selected": "deepseek-v4-flash", "unknownSecret": "$canaryField"},
                                "detail": {"instructions": "$canaryFragment"}
                            }
                        }""",
                    )
                    else -> RpcResult.Ok("""{"mode":"metadata","rows":[]}""")
                }
            },
        )
        val repository = DiagnosticsRepository(gateway)
        val controller = DiagnosticsController(
            repository = repository,
            sessionId = "S1",
            lead = true,
            clockMs = { 0L },
            formatSyncTime = { "12:00:00" },
            pollIntervalMs = 60_000L,
        )

        compose.setContent {
            DshTheme {
                DiagnosticsSheetBody(
                    controller = controller,
                    repository = repository,
                    id = "S1",
                    targetName = "Sesi utama · S1",
                    capacity = "0 worker aktif · batas belum diketahui",
                    agents = emptyList(),
                    parentSessionId = "S1",
                    hostName = "Host Uji",
                    connectionPhase = "CONNECTED",
                    onTarget = {},
                    onDismiss = {},
                    onDraft = {},
                )
            }
        }
        compose.waitForIdle()

        visible("Selesai").performClick()
        compose.waitForIdle()

        visible("Pilihan · deepseek-v4-flash")
        visible("Isi tidak direkam")
        compose.onNodeWithText(canaryFragment, substring = true).assertDoesNotExist()
        compose.onNodeWithText(canaryField, substring = true).assertDoesNotExist()
    }

    @Test
    fun confirmClearPromptAppearsWithoutTriggeringClearRpc() {
        val gateway = FakeUiGateway(
            onDiagnostics = { _, _, _ ->
                RpcResult.Ok("""{"mode":"metadata","allowInspect":true,"rows":[]}""")
            },
        )
        val repository = DiagnosticsRepository(gateway)
        val controller = DiagnosticsController(
            repository = repository,
            sessionId = "S1",
            lead = true,
            clockMs = { 0L },
            formatSyncTime = { "12:00:00" },
            pollIntervalMs = 60_000L,
        )

        compose.setContent {
            DshTheme {
                DiagnosticsSheetBody(
                    controller = controller,
                    repository = repository,
                    id = "S1",
                    targetName = "Sesi utama · S1",
                    capacity = "0 worker aktif · batas belum diketahui",
                    agents = emptyList(),
                    parentSessionId = "S1",
                    hostName = "Host Uji",
                    connectionPhase = "CONNECTED",
                    onTarget = {},
                    onDismiss = {},
                    onDraft = {},
                )
            }
        }
        compose.waitForIdle()

        visible("Hapus & nonaktifkan").performClick()
        compose.waitForIdle()

        visible("Hapus hanya bukti diagnostik Sesi utama · S1?")
        assertEquals(0, gateway.calls.count { it == "clear" })
    }

    @Test
    fun serverTabRendersPartialTelemetryResultsPerEndpoint() {
        val gateway = FakeUiGateway(
            onTelemetry = { endpoint, _ ->
                when (endpoint) {
                    "host/diagnosticCapabilities" -> RpcResult.Ok(
                        body("""{"version":1,"endpoints":["host/healthSnapshot","session/traceSummary"]}"""),
                    )
                    "host/healthSnapshot" -> RpcResult.Ok(
                        body("""{"status":"healthy","oomKillDelta":0}"""),
                    )
                    "session/traceSummary" -> RpcResult.Err(
                        RpcError(
                            code = "forbidden",
                            message = "raw secret token=DO_NOT_SHOW",
                            details = TransportFailures.details(TransportFailure.TRUST_FENCE, 403),
                        ),
                    )
                    else -> RpcResult.Ok(JsonObject(emptyMap()))
                }
            },
        )
        val repository = DiagnosticsRepository(gateway)

        compose.setContent {
            DshTheme {
                DiagnosticsServer(
                    repository = repository,
                    session = "S1",
                    hostName = "Host Uji",
                    phase = "CONNECTED",
                    mode = "metadata",
                    sync = "12:00:00",
                )
            }
        }
        compose.waitForIdle()

        visible("Periksa dukungan host").performClick()
        compose.waitForIdle()

        visible("Guardian · healthy")
        visible("Akses ditolak oleh kebijakan host.")
        compose.onNodeWithText("DO_NOT_SHOW", substring = true).assertDoesNotExist()
    }

    @Test
    fun serverTabDistinguishesDisabledUnavailableStaleAndRemoteAccessDenied() {
        val gateway = FakeUiGateway(
            onTelemetry = { endpoint, _ ->
                when (endpoint) {
                    "host/diagnosticCapabilities" -> RpcResult.Ok(
                        body(
                            """{
                                "version":1,
                                "endpoints":["host/healthSnapshot","session/traceSummary"],
                                "endpointStates":{
                                    "host/healthSnapshot":"stale",
                                    "session/orchestrationStatus":"disabled",
                                    "host/benchmarkSummary":"unavailable",
                                    "session/traceSummary":"available"
                                }
                            }""",
                        ),
                    )
                    "host/healthSnapshot" -> RpcResult.Ok(
                        body("""{"state":"stale","stale":true,"ageSeconds":300,"status":"WARNING (stale)"}"""),
                    )
                    "session/traceSummary" -> RpcResult.Err(
                        RpcError(code = "remote-access/denied", message = "token=DO_NOT_LEAK"),
                    )
                    else -> RpcResult.Ok(JsonObject(emptyMap()))
                }
            },
        )
        val repository = DiagnosticsRepository(gateway)

        compose.setContent {
            DshTheme {
                DiagnosticsServer(
                    repository = repository,
                    session = "S1",
                    hostName = "Host Uji",
                    phase = "CONNECTED",
                    mode = "metadata",
                    sync = "12:00:00",
                )
            }
        }
        compose.waitForIdle()

        visible("Periksa dukungan host").performClick()
        compose.waitForIdle()

        visible("Status data · Kedaluwarsa")
        visible("Guardian · WARNING (stale)")
        visible("Dinonaktifkan pada host ini.")
        visible("Sumber data sedang tidak tersedia pada host.")
        visible("Akses ditolak oleh kebijakan host.")
        compose.onNodeWithText("DO_NOT_LEAK", substring = true).assertDoesNotExist()
    }

    @Test
    fun workerDetailDoesNotOfferClarificationDraft() {
        val gateway = FakeUiGateway(
            onDiagnostics = { _, op, _ ->
                when (op) {
                    "list" -> RpcResult.Ok(
                        """{"mode":"metadata","rows":[{"eventId":"ev-ref","sessionId":"W1","kind":"attempt","outcome":"suspected_refusal","fields":{"conflict":"2 → 8"}}]}""",
                    )
                    "detail" -> RpcResult.Ok(
                        """{
                            "entry": {
                                "sessionId": "W1",
                                "eventId": "ev-ref",
                                "kind": "attempt",
                                "outcome": "suspected_refusal",
                                "at": "2026-12-22T01:00:00Z",
                                "fields": {"conflict": "2 → 8"}
                            }
                        }""",
                    )
                    else -> RpcResult.Ok("""{"mode":"metadata","rows":[]}""")
                }
            },
        )
        val repository = DiagnosticsRepository(gateway)
        val controller = DiagnosticsController(
            repository = repository,
            sessionId = "W1",
            lead = false,
            clockMs = { 0L },
            formatSyncTime = { "12:00:00" },
            pollIntervalMs = 60_000L,
        )

        compose.setContent {
            DshTheme {
                DiagnosticsSheetBody(
                    controller = controller,
                    repository = repository,
                    id = "W1",
                    targetName = "Worker · W1",
                    capacity = "1 worker aktif · batas belum diketahui",
                    agents = emptyList(),
                    parentSessionId = "S1",
                    hostName = "Host Uji",
                    connectionPhase = "CONNECTED",
                    onTarget = {},
                    onDismiss = {},
                    onDraft = {},
                )
            }
        }
        compose.waitForIdle()

        visible("Lihat bukti").performClick()
        compose.waitForIdle()

        visible("Tandai salah klasifikasi").performClick()
        compose.waitForIdle()

        compose.onNodeWithText("Perjelas permintaan").assertDoesNotExist()
    }
}
