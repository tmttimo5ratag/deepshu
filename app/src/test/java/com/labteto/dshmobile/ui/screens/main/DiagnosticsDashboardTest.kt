package com.labteto.dshmobile.ui.screens.main

import com.labteto.dshmobile.core.wire.RpcError
import com.labteto.dshmobile.core.wire.RpcResult
import com.labteto.dshmobile.core.wire.TransportFailure
import com.labteto.dshmobile.core.wire.TransportFailures
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class DiagnosticsDashboardTest {
    private fun body(text: String) = Json.parseToJsonElement(text).jsonObject

    // ------------------------------------------------------------------
    // Baseline 8 tests (preserved verbatim)
    // ------------------------------------------------------------------

    @Test fun listRejectsForeignSessionsAndRepeatedKeys() {
        val page = body("""{"rows":[{"eventId":"a","sessionId":"S"},{"eventId":"a"},{"eventId":"b","sessionId":"other"},{},{"eventId":"c"}]}""")
        assertEquals(listOf("a", "c"), page.eventsFor("S").map { it.field("eventId") })
    }

    @Test fun detailBindsEventAndSession() {
        val page = body("""{"entry":{"eventId":"a","sessionId":"S"}}""")
        assertNotNull(page.matchingEntry("S", "a"))
        assertNull(page.matchingEntry("S", "b"))
        assertNull(page.matchingEntry("T", "a"))
    }

    @Test fun inspectExpiresEvenWithMissingOrOversizedTtl() {
        assertEquals(0L, body("{}").remainingDetailMs(true, 0L))
        assertEquals(0L, body("""{"remainingMs":10}""").remainingDetailMs(true, 12L))
        assertEquals(899990L, body("""{"remainingMs":9999999}""").remainingDetailMs(true, 10L))
    }

    @Test fun missingModelIsNotMismatch() {
        assertFalse(body("""{"fields":{"selected":"A","sent":"A"}}""").differentModels())
        assertTrue(body("""{"fields":{"selected":"A","reported":"B"}}""").differentModels())
    }

    @Test fun runtimeDoesNotMasqueradeAsNetworkFailure() {
        val row = body("""{"kind":"runtime","outcome":"operational_error"}""")
        assertTrue(DiagnosticGroup.Tools.accepts(row))
        assertFalse(DiagnosticGroup.Network.accepts(row))
        assertTrue(row.attention())
    }

    @Test fun providerAndConflictRemainVisibleOnCompletedTurn() {
        val row = body("""{"kind":"attempt","outcome":"completed","fields":{"sent":"A","conflict":"2 → 8"}}""")
        assertTrue(DiagnosticGroup.Provider.accepts(row))
        assertTrue(DiagnosticGroup.Responses.accepts(row))
        assertTrue(row.attention())
        assertFalse(body("""{"kind":"attempt","outcome":"completed"}""").attention())
    }

    @Test fun acceptsOnlyVersionedReadEndpoints() {
        assertTrue(body("""{"version":2,"endpoints":["host/healthSnapshot"]}""").optionalEndpoints().isEmpty())
        val reply = body("""{"version":1,"endpoints":["host/healthSnapshot","host/restart","session/clear"]}""")
        assertEquals(setOf("host/healthSnapshot"), reply.optionalEndpoints())
    }

    @Test fun telemetryRequiresSessionAndDoesNotExposeOtherFields() {
        val row = body("""{"sessionId":"x","phase":"wait","internal":"private"}""")
        assertFalse(row.forTarget("session/traceSummary", "y"))
        assertFalse(body("{}").forTarget("session/traceSummary", "y"))
        assertTrue(row.forTarget("session/traceSummary", "x"))
        assertEquals(listOf("Fase · wait"), row.telemetryRows("session/traceSummary"))
    }

    // ------------------------------------------------------------------
    // Fake RPC gateway for deterministic Phase 2A–2C regression tests
    // ------------------------------------------------------------------

    private class FakeDiagnosticsGateway(
        var currentFlag: Boolean = true,
        var onDiagnostics: suspend (session: String, op: String, arg: String) -> RpcResult<String> = { _, _, _ ->
            RpcResult.Ok("""{"mode":"off","rows":[]}""")
        },
        var onTelemetry: suspend (endpoint: String, session: String) -> RpcResult<JsonElement> = { _, _ ->
            RpcResult.Ok(JsonObject(emptyMap()))
        },
    ) : DiagnosticsRpcGateway {
        val diagnosticsCalls = mutableListOf<Triple<String, String, String>>()
        val telemetryCalls = mutableListOf<Pair<String, String>>()

        override fun isCurrent(): Boolean = currentFlag

        override suspend fun callDiagnostics(session: String, operation: String, argument: String): RpcResult<String> {
            diagnosticsCalls.add(Triple(session, operation, argument))
            return onDiagnostics(session, operation, argument)
        }

        override suspend fun callTelemetry(endpoint: String, session: String): RpcResult<JsonElement> {
            telemetryCalls.add(endpoint to session)
            return onTelemetry(endpoint, session)
        }
    }

    // ------------------------------------------------------------------
    // Phase 2A — Mode, privacy, metadata allowlist, and monotonic expiry
    // ------------------------------------------------------------------

    @Test fun a01MetadataModeSuppressesInspectFragmentsEvenWithoutRemainingMs() {
        val canary = "CANARY_SECRET_A01"
        val response = body(
            """{
                "entry": {
                    "sessionId": "S1",
                    "eventId": "ev-1",
                    "kind": "attempt",
                    "outcome": "completed",
                    "fields": {"selected": "deepseek-v4-flash", "httpStatus": 200},
                    "detail": {"instructions": "$canary", "adapterSystem": "$canary", "responseHints": "$canary"}
                }
            }""",
        )
        assertEquals(0L, response.remainingDetailMs(inspect = false, elapsed = 0L))
        val resolved = response.resolveDetail(session = "S1", event = "ev-1", activeMode = "metadata", elapsedMs = 0L)
        assertNotNull(resolved)
        assertEquals("deepseek-v4-flash", resolved!!.metadata.field("selected"))
        assertEquals("200", resolved.metadata.field("httpStatus"))
        assertNull(resolved.fragments)
        assertEquals(0L, resolved.fragmentTtlMs)
        assertFalse(resolved.metadata.toString().contains(canary))
    }

    @Test fun a02InspectRejectsMissingMalformedNegativeZeroOrExhaustedRemainingMs() {
        val canary = "CANARY_SECRET_A02"
        val entry = """"entry":{"sessionId":"S1","eventId":"ev-1","kind":"attempt","outcome":"completed","detail":{"instructions":"$canary"}}"""
        val cases = listOf(
            body("""{$entry}""") to 0L,
            body("""{"remainingMs":"not-a-number",$entry}""") to 0L,
            body("""{"remainingMs":-50,$entry}""") to 0L,
            body("""{"remainingMs":0,$entry}""") to 0L,
            body("""{"remainingMs":200,$entry}""") to 200L,
            body("""{"remainingMs":200,$entry}""") to 250L,
        )
        for ((payload, elapsed) in cases) {
            val resolved = payload.resolveDetail(session = "S1", event = "ev-1", activeMode = "inspect", elapsedMs = elapsed)
            assertNotNull(resolved)
            assertNull("Fragments must be suppressed for payload=$payload elapsed=$elapsed", resolved!!.fragments)
            assertEquals(0L, resolved.fragmentTtlMs)
        }
    }

    @Test fun a03InspectFragmentsExpireAtMonotonicDeadlineAccountingForRpcLatency() = runTest {
        val canary = "CANARY_INSPECT_EXCERPT_A03"
        val gateway = FakeDiagnosticsGateway(
            onDiagnostics = { _, op, _ ->
                when (op) {
                    "list" -> RpcResult.Ok("""{"mode":"inspect","allowInspect":true,"rows":[{"eventId":"ev-1","sessionId":"S1","kind":"attempt","outcome":"completed"}]}""")
                    "detail" -> {
                        delay(200L)
                        RpcResult.Ok(
                            """{
                                "remainingMs": 1000,
                                "entry": {
                                    "sessionId": "S1",
                                    "eventId": "ev-1",
                                    "kind": "attempt",
                                    "outcome": "completed",
                                    "fields": {"selected": "deepseek-v4-flash"},
                                    "detail": {"instructions": "$canary"}
                                }
                            }""",
                        )
                    }
                    else -> error("Unexpected op=$op")
                }
            },
        )
        val controller = DiagnosticsController(
            repository = DiagnosticsRepository(gateway),
            sessionId = "S1",
            lead = true,
            clockMs = { testScheduler.currentTime },
            formatSyncTime = { "12:00:00" },
        )
        controller.start(this)
        runCurrent()
        assertEquals("inspect", controller.state.value.mode)

        controller.request(this, "detail", "ev-1")
        advanceTimeBy(200L)
        runCurrent()
        assertEquals(canary, controller.state.value.inspectFragments?.instructions)

        advanceTimeBy(799L)
        runCurrent()
        assertEquals(canary, controller.state.value.inspectFragments?.instructions)

        advanceTimeBy(1L)
        runCurrent()
        assertNull(controller.state.value.inspectFragments)
        assertNotNull(controller.state.value.detail)
        controller.stop()
    }

    @Test fun a04InspectTtlIsCappedAtFifteenMinutesMinusLatency() {
        val payload = body(
            """{
                "remainingMs": 99999999,
                "entry": {
                    "sessionId": "S1",
                    "eventId": "ev-1",
                    "kind": "attempt",
                    "outcome": "completed",
                    "detail": {"instructions": "safe-excerpt"}
                }
            }""",
        )
        val resolved = payload.resolveDetail(session = "S1", event = "ev-1", activeMode = "inspect", elapsedMs = 500L)
        assertNotNull(resolved)
        assertEquals(MAX_INSPECT_TTL_MS - 500L, resolved!!.fragmentTtlMs)
        assertEquals("safe-excerpt", resolved.fragments?.instructions)
    }

    @Test fun a05DetailMismatchSessionOrEventIsRejectedAndClearsState() = runTest {
        val gateway = FakeDiagnosticsGateway(
            onDiagnostics = { _, op, _ ->
                when (op) {
                    "list" -> RpcResult.Ok("""{"mode":"metadata","rows":[{"eventId":"ev-1","sessionId":"S1"}]}""")
                    "detail" -> RpcResult.Ok("""{"entry":{"sessionId":"FOREIGN","eventId":"ev-1","kind":"attempt","outcome":"completed"}}""")
                    else -> error("Unexpected op=$op")
                }
            },
        )
        val controller = DiagnosticsController(
            repository = DiagnosticsRepository(gateway),
            sessionId = "S1",
            lead = true,
            clockMs = { testScheduler.currentTime },
            formatSyncTime = { "12:00:00" },
        )
        controller.start(this)
        runCurrent()
        controller.request(this, "detail", "ev-1")
        runCurrent()

        assertNull(controller.state.value.detail)
        assertNull(controller.state.value.inspectFragments)
        assertEquals(DiagnosticErrorKind.MALFORMED_RESPONSE, controller.state.value.failure?.kind)
        controller.stop()
    }

    @Test fun a06InactiveModeDropsRowsAndContradictingDetailModeIsRejected() {
        for (inactive in listOf("off", "disabled", "unavailable", "capacity")) {
            val page = body("""{"mode":"$inactive","rows":[{"eventId":"ev-1","sessionId":"S1"}]}""")
            assertTrue("Mode $inactive must not expose rows", page.eventsFor("S1").isEmpty())
        }
        val contradictingDetail = body(
            """{
                "mode": "inspect",
                "remainingMs": 60000,
                "entry": {"sessionId": "S1", "eventId": "ev-1", "detail": {"instructions": "CANARY_A06"}}
            }""",
        )
        assertNull(contradictingDetail.resolveDetail("S1", "ev-1", activeMode = "metadata", elapsedMs = 0L))
        assertNull(
            body("""{"mode":"off","entry":{"sessionId":"S1","eventId":"ev-1"}}""")
                .resolveDetail("S1", "ev-1", activeMode = "inspect", elapsedMs = 0L),
        )
    }

    @Test fun a07UnknownFieldsAndOversizedValuesAreFilteredAndBounded() {
        val canary = "CANARY_UNKNOWN_FIELD_A07"
        val oversized = "M".repeat(300)
        val raw = body(
            """{
                "entry": {
                    "sessionId": "S1",
                    "eventId": "ev-1",
                    "kind": "attempt",
                    "outcome": "completed",
                    "fields": {
                        "unknownSecret": "$canary",
                        "selected": "$oversized",
                        "httpStatus": "not-an-int",
                        "errno": -28,
                        "contextWindowLimited": true
                    }
                }
            }""",
        )
        val resolved = raw.resolveDetail("S1", "ev-1", activeMode = "metadata", elapsedMs = 0L)
        assertNotNull(resolved)
        val fields = resolved!!.metadata.fields
        assertFalse(fields.containsKey("unknownSecret"))
        assertFalse(fields.values.any { it.contains(canary) })
        assertFalse(fields.containsKey("httpStatus"))
        assertEquals("-28", fields["errno"])
        assertEquals("true", fields["contextWindowLimited"])
        val selected = fields["selected"]!!
        assertTrue(selected.length <= 120)
        assertTrue(selected.endsWith("…"))
    }

    // ------------------------------------------------------------------
    // Phase 2B — Polling consistency, confirmations, comparison, and drafts
    // ------------------------------------------------------------------

    @Test fun b01SameModePollingPreservesConfirmClearWithoutSendingClear() = runTest {
        val gateway = FakeDiagnosticsGateway(
            onDiagnostics = { _, _, _ ->
                RpcResult.Ok("""{"mode":"metadata","allowInspect":true,"rows":[]}""")
            },
        )
        val controller = DiagnosticsController(
            repository = DiagnosticsRepository(gateway),
            sessionId = "S1",
            lead = true,
            clockMs = { testScheduler.currentTime },
            formatSyncTime = { "12:00:00" },
        )
        controller.start(this)
        runCurrent()
        assertEquals("metadata", controller.state.value.mode)

        controller.openConfirmClear()
        controller.request(this, "list")
        runCurrent()
        assertTrue(controller.state.value.confirmClear)

        // Two 3-second polling cycles in same metadata mode
        advanceTimeBy(3_000L)
        runCurrent()
        assertTrue("Confirm dialog must stay open after poll #1", controller.state.value.confirmClear)

        advanceTimeBy(3_000L)
        runCurrent()
        assertTrue("Confirm dialog must stay open after poll #2", controller.state.value.confirmClear)

        assertTrue(gateway.diagnosticsCalls.none { it.second == "clear" })
        controller.stop()
    }

    @Test fun b02ConsentSurvivesSameModeRefreshAndCancelsWhenAllowInspectRevoked() = runTest {
        var allowInspect = true
        val gateway = FakeDiagnosticsGateway(
            onDiagnostics = { _, _, _ ->
                RpcResult.Ok("""{"mode":"metadata","allowInspect":$allowInspect,"rows":[]}""")
            },
        )
        val controller = DiagnosticsController(
            repository = DiagnosticsRepository(gateway),
            sessionId = "S1",
            lead = true,
            clockMs = { testScheduler.currentTime },
            formatSyncTime = { "12:00:00" },
        )
        controller.start(this)
        runCurrent()
        controller.openConsent()
        controller.request(this, "list")
        runCurrent()
        assertTrue(controller.state.value.consent)

        advanceTimeBy(3_000L)
        runCurrent()
        assertTrue("Consent should remain while allowInspect=true", controller.state.value.consent)

        allowInspect = false
        advanceTimeBy(3_000L)
        runCurrent()
        assertFalse("Consent must cancel when allowInspect becomes false", controller.state.value.consent)
        controller.stop()
    }

    @Test fun b03ComparisonBaselinePreservedOnOlderPageAndClearedOnAgentsOrServerTab() = runTest {
        val gateway = FakeDiagnosticsGateway(
            onDiagnostics = { _, op, arg ->
                when (op) {
                    "list" -> RpcResult.Ok("""{"mode":"metadata","more":true,"rows":[{"eventId":"ev-1","sessionId":"S1","seq":30,"kind":"attempt","outcome":"completed"}]}""")
                    "detail" -> RpcResult.Ok("""{"entry":{"sessionId":"S1","eventId":"$arg","kind":"attempt","outcome":"completed","fields":{"selected":"deepseek-v4-flash","unknownSecret":"CANARY_B03"},"detail":{"instructions":"CANARY_B03_FRAG"}}}""")
                    else -> error("Unexpected op=$op")
                }
            },
        )
        val controller = DiagnosticsController(
            repository = DiagnosticsRepository(gateway),
            sessionId = "S1",
            lead = true,
            clockMs = { testScheduler.currentTime },
            formatSyncTime = { "12:00:00" },
        )
        controller.start(this)
        runCurrent()
        controller.navigate(this, DiagnosticTab.History)
        controller.request(this, "list", "30")
        runCurrent()
        controller.request(this, "detail", "ev-1")
        runCurrent()

        controller.startCompare(this)
        runCurrent()
        val baseline = controller.state.value.baseline
        assertNotNull(baseline)
        assertEquals("ev-1", baseline!!.eventId)
        assertFalse(baseline.fields.containsKey("unknownSecret"))
        assertFalse(baseline.toString().contains("CANARY_B03"))

        // Navigating to Overview clears cursor but preserves baseline within same session
        controller.navigate(this, DiagnosticTab.Overview)
        runCurrent()
        assertEquals("ev-1", controller.state.value.baseline?.eventId)

        // Navigating to Agents clears baseline and stops event polling
        controller.navigate(this, DiagnosticTab.Agents)
        assertNull(controller.state.value.baseline)
        val callsBeforeWait = gateway.diagnosticsCalls.size
        advanceTimeBy(6_000L)
        runCurrent()
        assertEquals(callsBeforeWait, gateway.diagnosticsCalls.size)
        controller.stop()
    }

    @Test fun b04LateResponseFromOldHostDoesNotOverwriteAfterReconnect() = runTest {
        val gate = CompletableDeferred<RpcResult<String>>()
        val gateway = FakeDiagnosticsGateway(
            onDiagnostics = { _, _, _ -> gate.await() },
        )
        val controller = DiagnosticsController(
            repository = DiagnosticsRepository(gateway),
            sessionId = "S1",
            lead = true,
            clockMs = { testScheduler.currentTime },
            formatSyncTime = { "12:00:00" },
        )
        controller.start(this)
        runCurrent()

        // Host changes / reconnects before old response arrives
        gateway.currentFlag = false
        gate.complete(RpcResult.Ok("""{"mode":"metadata","rows":[{"eventId":"stale","sessionId":"S1"}]}"""))
        runCurrent()

        assertTrue(controller.state.value.rows.isEmpty())
        assertEquals(DiagnosticErrorKind.HOST_CHANGED, controller.state.value.failure?.kind)
        controller.stop()
    }

    @Test fun b05StopCancelsPollingAndClearsFragmentsWithoutDuplicateOnRestart() = runTest {
        val gateway = FakeDiagnosticsGateway(
            onDiagnostics = { _, op, _ ->
                if (op == "detail") {
                    RpcResult.Ok("""{"remainingMs":60000,"entry":{"sessionId":"S1","eventId":"ev-1","kind":"attempt","outcome":"completed","detail":{"instructions":"CANARY_B05"}}}""")
                } else {
                    RpcResult.Ok("""{"mode":"inspect","rows":[{"eventId":"ev-1","sessionId":"S1"}]}""")
                }
            },
        )
        val controller = DiagnosticsController(
            repository = DiagnosticsRepository(gateway),
            sessionId = "S1",
            lead = true,
            clockMs = { testScheduler.currentTime },
            formatSyncTime = { "12:00:00" },
        )
        controller.start(this)
        runCurrent()
        controller.request(this, "detail", "ev-1")
        runCurrent()
        assertEquals("CANARY_B05", controller.state.value.inspectFragments?.instructions)

        // Simulate lifecycle STOPPED
        controller.stop()
        assertNull(controller.state.value.inspectFragments)
        assertNull(controller.state.value.detail)
        val callsAtStop = gateway.diagnosticsCalls.size
        advanceTimeBy(9_000L)
        runCurrent()
        assertEquals(callsAtStop, gateway.diagnosticsCalls.size)

        // Simulate returning to STARTED with a fresh controller: single list poll, no old fragment
        val restarted = DiagnosticsController(
            repository = DiagnosticsRepository(gateway),
            sessionId = "S1",
            lead = true,
            clockMs = { testScheduler.currentTime },
            formatSyncTime = { "12:00:00" },
        )
        restarted.start(this)
        runCurrent()
        assertNull(restarted.state.value.inspectFragments)
        assertEquals(callsAtStop + 1, gateway.diagnosticsCalls.size)
        advanceTimeBy(3_000L)
        runCurrent()
        assertEquals(callsAtStop + 2, gateway.diagnosticsCalls.size)
        restarted.stop()
    }

    @Test fun b06DoubleTapClearFiresOnceAndDoesNotAutoReplayAfterTimeoutOrReconnect() = runTest {
        val gateway = FakeDiagnosticsGateway(
            onDiagnostics = { _, op, _ ->
                when (op) {
                    "list" -> RpcResult.Ok("""{"mode":"metadata","rows":[]}""")
                    "clear" -> {
                        delay(20_000L)
                        RpcResult.Ok("""{"mode":"off","rows":[]}""")
                    }
                    else -> error("Unexpected op=$op")
                }
            },
        )
        val controller = DiagnosticsController(
            repository = DiagnosticsRepository(gateway, queryTimeoutMs = 15_000L),
            sessionId = "S1",
            lead = true,
            clockMs = { testScheduler.currentTime },
            formatSyncTime = { "12:00:00" },
        )
        controller.start(this)
        runCurrent()

        // Double tap clear
        controller.openConfirmClear()
        controller.request(this, "clear")
        controller.request(this, "clear")
        advanceTimeBy(15_000L)
        runCurrent()

        assertEquals(1, gateway.diagnosticsCalls.count { it.second == "clear" })
        assertTrue(controller.state.value.unconfirmedClear)
        assertTrue(controller.state.value.failure?.message?.contains("belum terkonfirmasi") == true)

        // Waiting longer must not auto-replay clear
        advanceTimeBy(30_000L)
        runCurrent()
        assertEquals(1, gateway.diagnosticsCalls.count { it.second == "clear" })

        // Reconnect starts fresh read-only list without replaying clear
        controller.stop()
        val reconnected = DiagnosticsController(
            repository = DiagnosticsRepository(gateway, queryTimeoutMs = 15_000L),
            sessionId = "S1",
            lead = true,
            clockMs = { testScheduler.currentTime },
            formatSyncTime = { "12:00:00" },
        )
        reconnected.start(this)
        runCurrent()
        assertEquals(1, gateway.diagnosticsCalls.count { it.second == "clear" })
        assertEquals("list", gateway.diagnosticsCalls.last().second)
        reconnected.stop()
    }

    @Test fun b07AndB08DraftClarificationRespectsLeadScopeAndNeverAutoSends() = runTest {
        val gateway = FakeDiagnosticsGateway(
            onDiagnostics = { _, op, _ ->
                if (op == "detail") {
                    RpcResult.Ok(
                        """{
                            "entry": {
                                "sessionId": "S1",
                                "eventId": "ev-refusal",
                                "kind": "attempt",
                                "outcome": "suspected_refusal",
                                "fields": {"conflict": "2 → 8"}
                            }
                        }""",
                    )
                } else {
                    RpcResult.Ok("""{"mode":"metadata","rows":[{"eventId":"ev-refusal","sessionId":"S1"}]}""")
                }
            },
        )
        // Worker (lead = false) cannot open or submit clarification draft (B08)
        val workerController = DiagnosticsController(
            repository = DiagnosticsRepository(gateway),
            sessionId = "S1",
            lead = false,
            clockMs = { testScheduler.currentTime },
            formatSyncTime = { "12:00:00" },
        )
        workerController.start(this)
        runCurrent()
        workerController.request(this, "detail", "ev-refusal")
        runCurrent()
        workerController.toggleAcknowledge()
        workerController.startDraft()
        assertNull(workerController.state.value.draft)
        val delivered = mutableListOf<String>()
        assertFalse(workerController.submitDraft { delivered.add(it) })
        assertTrue(delivered.isEmpty())
        workerController.stop()

        // Lead session: cancel keeps existing draft intact and sends zero messages (B07)
        val leadController = DiagnosticsController(
            repository = DiagnosticsRepository(gateway),
            sessionId = "S1",
            lead = true,
            clockMs = { testScheduler.currentTime },
            formatSyncTime = { "12:00:00" },
        )
        leadController.start(this)
        runCurrent()
        leadController.request(this, "detail", "ev-refusal")
        runCurrent()
        leadController.toggleAcknowledge()
        leadController.startDraft()
        leadController.editDraft("Fokus hanya pada modul Android")
        leadController.cancelDraft()
        assertNull(leadController.state.value.draft)
        assertFalse(leadController.state.value.acknowledge)
        assertTrue(delivered.isEmpty())
        leadController.stop()
    }

    // ------------------------------------------------------------------
    // Phase 2C — RPC errors, telemetry partial results, cancellation, allowlist
    // ------------------------------------------------------------------

    @Test fun c01DistinguishesLocalTimeoutDnsAndTlsWithoutRawErrorLeakage() = runTest {
        val rawSecret = "token=SECRET_C01 /home/user/private.key"
        val timeoutGateway = FakeDiagnosticsGateway(
            onDiagnostics = { _, _, _ ->
                delay(20_000L)
                RpcResult.Ok("""{"mode":"off"}""")
            },
        )
        val timeoutReply = DiagnosticsRepository(timeoutGateway, queryTimeoutMs = 15_000L).query("S1", "list", "")
        assertEquals(DiagnosticErrorKind.LOCAL_TIMEOUT, timeoutReply.errorDetail?.kind)

        val dnsErr = RpcError("internal", "UnknownHostException $rawSecret", TransportFailures.details(TransportFailure.DNS))
        val tlsErr = RpcError("internal", "SSLHandshakeException $rawSecret", TransportFailures.details(TransportFailure.TLS))
        val dnsReply = DiagnosticsRepository(FakeDiagnosticsGateway(onDiagnostics = { _, _, _ -> RpcResult.Err(dnsErr) })).query("S1", "list", "")
        val tlsReply = DiagnosticsRepository(FakeDiagnosticsGateway(onDiagnostics = { _, _, _ -> RpcResult.Err(tlsErr) })).query("S1", "list", "")

        assertEquals(DiagnosticErrorKind.TRANSPORT_DNS, dnsReply.errorDetail?.kind)
        assertEquals(DiagnosticErrorKind.TRANSPORT_TLS, tlsReply.errorDetail?.kind)
        assertNotEquals(timeoutReply.error, dnsReply.error)
        assertNotEquals(dnsReply.error, tlsReply.error)
        for (msg in listOfNotNull(timeoutReply.error, dnsReply.error, tlsReply.error)) {
            assertFalse("Must not leak raw error or secrets: $msg", msg.contains("SECRET_C01") || msg.contains("Exception") || msg.contains("/home/"))
        }
    }

    @Test fun c02CapabilitiesDistinguishValidEmptyAccessDeniedAndMalformed() = runTest {
        val emptySnap = DiagnosticsRepository(
            FakeDiagnosticsGateway(onTelemetry = { _, _ -> RpcResult.Ok(body("""{"version":1,"endpoints":[]}""")) }),
        ).snapshot("S1")
        assertNull(emptySnap.capabilitiesError)
        assertTrue(emptySnap.capabilitiesConfirmedEmpty)

        val deniedErr = RpcError("forbidden", "403 Host fence", TransportFailures.details(TransportFailure.TRUST_FENCE, 403))
        val deniedSnap = DiagnosticsRepository(
            FakeDiagnosticsGateway(onTelemetry = { _, _ -> RpcResult.Err(deniedErr) }),
        ).snapshot("S1")
        assertEquals(DiagnosticErrorKind.ACCESS_DENIED, deniedSnap.capabilitiesError?.kind)
        assertFalse(deniedSnap.capabilitiesConfirmedEmpty)

        val malformedSnap = DiagnosticsRepository(
            FakeDiagnosticsGateway(onTelemetry = { _, _ -> RpcResult.Ok(body("""{"version":1,"endpoints":"broken"}""")) }),
        ).snapshot("S1")
        assertEquals(DiagnosticErrorKind.MALFORMED_RESPONSE, malformedSnap.capabilitiesError?.kind)
    }

    @Test fun c03TelemetryReturnsPartialResultsPerEndpoint() = runTest {
        val gateway = FakeDiagnosticsGateway(
            onTelemetry = { endpoint, _ ->
                when (endpoint) {
                    "host/diagnosticCapabilities" -> RpcResult.Ok(body("""{"version":1,"endpoints":["host/healthSnapshot","session/traceSummary"]}"""))
                    "host/healthSnapshot" -> RpcResult.Ok(body("""{"status":"healthy","oomKillDelta":0}"""))
                    "session/traceSummary" -> {
                        delay(10_000L)
                        RpcResult.Ok(body("""{"sessionId":"S1","phase":"wait"}"""))
                    }
                    else -> error("Unexpected endpoint=$endpoint")
                }
            },
        )
        val snap = DiagnosticsRepository(gateway, telemetryTimeoutMs = 5_000L).snapshot("S1")
        assertNull(snap.capabilitiesError)
        val health = snap.endpoints["host/healthSnapshot"] as? TelemetryEndpointResult.Loaded
        assertNotNull(health)
        assertTrue(health!!.rows.any { it.contains("healthy") })

        val trace = snap.endpoints["session/traceSummary"] as? TelemetryEndpointResult.Failed
        assertNotNull(trace)
        assertEquals(DiagnosticErrorKind.LOCAL_TIMEOUT, trace!!.error.kind)
        assertEquals(TelemetryEndpointResult.Unsupported, snap.endpoints["host/benchmarkSummary"])
    }

    @Test fun c04CancellationExceptionPropagatesWithoutFakeError() = runTest {
        val gate = CompletableDeferred<Unit>()
        val gateway = FakeDiagnosticsGateway(
            onDiagnostics = { _, _, _ ->
                gate.complete(Unit)
                delay(60_000L)
                RpcResult.Ok("""{"mode":"off"}""")
            },
        )
        val repo = DiagnosticsRepository(gateway)
        val deferred = async { repo.query("S1", "list", "") }
        gate.await()
        deferred.cancel()
        try {
            deferred.await()
            fail("Expected CancellationException to propagate")
        } catch (_: CancellationException) {
            // Expected
        }
    }

    @Test fun c05AllowlistBlocksForeignEndpointsAndRejectsForeignSessionTrace() = runTest {
        val gateway = FakeDiagnosticsGateway(
            onTelemetry = { endpoint, _ ->
                when (endpoint) {
                    "host/diagnosticCapabilities" -> RpcResult.Ok(
                        body("""{"version":1,"endpoints":["host/restart","session/clear","session/traceSummary"]}"""),
                    )
                    "session/traceSummary" -> RpcResult.Ok(
                        body("""{"sessionId":"OTHER_SESSION","phase":"secret_phase","traceId":"tr-9"}"""),
                    )
                    else -> error("Foreign endpoint must never be called: $endpoint")
                }
            },
        )
        val snap = DiagnosticsRepository(gateway).snapshot("S1")
        assertTrue(gateway.telemetryCalls.none { it.first == "host/restart" || it.first == "session/clear" })
        val trace = snap.endpoints["session/traceSummary"] as? TelemetryEndpointResult.Failed
        assertNotNull(trace)
        assertEquals(DiagnosticErrorKind.MALFORMED_RESPONSE, trace!!.error.kind)
    }

    @Test fun listRetainsOnlyTypedMetadataAndNoFragments() {
        val row = body("""{"mode":"metadata","rows":[{"eventId":"a","seq":5,"extra":"CANARY",
            "detail":{"instructions":"CANARY"},"fields":{"selected":42,"sent":"ok","attempt":"1",
            "contextWindowLimited":"true","unknown":"CANARY","errno":-28}}]}""").eventsFor("S").single()
        assertFalse(row.toString().contains("CANARY"))
        assertEquals(setOf("sent", "errno"), row.facts().keys)
        assertEquals("5", row.field("seq"))
        assertEquals(0L, body("""{"remainingMs":"50"}""").remainingDetailMs(true, 0))
    }

    @Test fun mutationsRequireConfirmationAndInspectCannotReplay() = runTest {
        val gateway = FakeDiagnosticsGateway(onDiagnostics = { _, op, _ ->
            if (op == "inspect") delay(20_000)
            RpcResult.Ok("""{"mode":"metadata","allowInspect":true,"rows":[]}""")
        })
        val controller = DiagnosticsController(DiagnosticsRepository(gateway), "S", true, { testScheduler.currentTime })
        controller.start(this)
        runCurrent()
        for (op in listOf("clear", "inspect", "unknown")) {
            controller.request(this, op)
            runCurrent()
        }
        assertEquals(listOf("list"), gateway.diagnosticsCalls.map { it.second })
        controller.openConsent()
        repeat(2) { controller.request(this, "inspect") }
        advanceTimeBy(15_001)
        runCurrent()
        assertEquals(DiagnosticErrorKind.LOCAL_TIMEOUT, controller.state.value.failure?.kind)
        assertFalse(controller.state.value.consent)
        controller.stop()
        controller.start(this)
        advanceTimeBy(6_001)
        runCurrent()
        assertEquals(1, gateway.diagnosticsCalls.count { it.second == "inspect" })
        assertEquals("list", gateway.diagnosticsCalls.last().second)
        controller.stop()
    }

    @Test fun f01CapabilitiesEndpointStatesDistinguishNonActiveStates() = runTest {
        val gateway = FakeDiagnosticsGateway(
            onTelemetry = { endpoint, _ ->
                assertEquals("host/diagnosticCapabilities", endpoint)
                RpcResult.Ok(
                    body(
                        """{
                            "version":1,
                            "endpoints":[],
                            "endpointStates":{
                                "host/healthSnapshot":"unavailable",
                                "session/orchestrationStatus":"disabled",
                                "session/traceSummary":"disabled",
                                "host/benchmarkSummary":"error"
                            }
                        }""",
                    ),
                )
            },
        )
        val snap = DiagnosticsRepository(gateway).snapshot("S1")
        assertNull(snap.capabilitiesError)
        assertFalse(snap.capabilitiesConfirmedEmpty)
        assertTrue(snap.endpoints["host/healthSnapshot"] is TelemetryEndpointResult.Unavailable)
        assertTrue(snap.endpoints["session/orchestrationStatus"] is TelemetryEndpointResult.Disabled)
        assertTrue(snap.endpoints["session/traceSummary"] is TelemetryEndpointResult.Disabled)
        assertTrue(snap.endpoints["host/benchmarkSummary"] is TelemetryEndpointResult.Failed)
    }

    @Test fun f02RemoteAccessDeniedMapsToAccessDeniedWithoutLeakingMessage() {
        val classified = classifyRpcError(
            RpcError(code = "remote-access/denied", message = "secret_session_token=CANARY"),
        )
        assertEquals(DiagnosticErrorKind.ACCESS_DENIED, classified.kind)
        assertFalse(classified.message.contains("CANARY"))
        assertEquals("Akses ditolak oleh kebijakan host.", classified.message)
    }

    @Test fun f03PerEndpointStateDistinguishesDisabledUnavailableErrorAndRedactsRawReason() = runTest {
        val gateway = FakeDiagnosticsGateway(
            onTelemetry = { endpoint, _ ->
                when (endpoint) {
                    "host/diagnosticCapabilities" -> RpcResult.Ok(
                        body(
                            """{
                                "version":1,
                                "endpoints":[
                                    "host/healthSnapshot",
                                    "host/benchmarkSummary",
                                    "session/orchestrationStatus",
                                    "session/traceSummary"
                                ]
                            }""",
                        ),
                    )
                    "host/healthSnapshot" -> RpcResult.Ok(
                        body("""{"state":"error","reason":"/secret/host/path?token=CANARY"}"""),
                    )
                    "host/benchmarkSummary" -> RpcResult.Ok(
                        body("""{"state":"unavailable","reason":"benchmark-summary-missing"}"""),
                    )
                    "session/orchestrationStatus" -> RpcResult.Ok(
                        body("""{"sessionId":"S1","state":"disabled","reason":"telemetry-disabled"}"""),
                    )
                    "session/traceSummary" -> RpcResult.Ok(
                        body("""{"sessionId":"S1","state":"empty","enabled":true,"reason":"no-trace-records"}"""),
                    )
                    else -> error("Unexpected endpoint=$endpoint")
                }
            },
        )
        val snap = DiagnosticsRepository(gateway).snapshot("S1")
        val health = snap.endpoints["host/healthSnapshot"] as? TelemetryEndpointResult.Failed
        assertNotNull(health)
        assertFalse(health!!.error.message.contains("CANARY"))
        assertFalse(health.error.message.contains("/secret/host/path"))
        assertTrue(snap.endpoints["host/benchmarkSummary"] is TelemetryEndpointResult.Unavailable)
        assertTrue(snap.endpoints["session/orchestrationStatus"] is TelemetryEndpointResult.Disabled)
        assertEquals(TelemetryEndpointResult.Empty, snap.endpoints["session/traceSummary"])
    }

    @Test fun f04StaleFlagsAndAgeSecondsMarkStaleWithoutDuplicateLabel() = runTest {
        val gateway = FakeDiagnosticsGateway(
            onTelemetry = { endpoint, _ ->
                when (endpoint) {
                    "host/diagnosticCapabilities" -> RpcResult.Ok(
                        body("""{"version":1,"endpoints":["host/healthSnapshot","host/benchmarkSummary"]}"""),
                    )
                    "host/healthSnapshot" -> RpcResult.Ok(
                        body("""{"state":"stale","stale":true,"ageSeconds":300,"status":"WARNING (stale)"}"""),
                    )
                    "host/benchmarkSummary" -> RpcResult.Ok(
                        body("""{"state":"stale","stale":true,"ageSeconds":7200,"commit":"abc123"}"""),
                    )
                    else -> error("Unexpected endpoint=$endpoint")
                }
            },
        )
        val snap = DiagnosticsRepository(gateway).snapshot("S1")
        val health = snap.endpoints["host/healthSnapshot"] as? TelemetryEndpointResult.Loaded
        assertNotNull(health)
        assertTrue(health!!.stale)
        assertEquals(1, health.rows.joinToString("\n").lowercase().split("(stale)").size - 1)
        assertTrue(health.rows.any { it.contains("300") })

        val bench = snap.endpoints["host/benchmarkSummary"] as? TelemetryEndpointResult.Loaded
        assertNotNull(bench)
        assertTrue(bench!!.stale)
        assertTrue(bench.rows.any { it.contains("kedaluwarsa", ignoreCase = true) || it.contains("stale", ignoreCase = true) })
        assertTrue(bench.rows.any { it.contains("7200") })
    }

    @Test fun f01MalformedAndLegacyEndpointStatesAndDriftAreHandledSafely() = runTest {
        val malformed = DiagnosticsRepository(
            FakeDiagnosticsGateway(onTelemetry = { _, _ ->
                RpcResult.Ok(body("""{"version":1,"endpoints":[],"endpointStates":"broken"}"""))
            }),
        ).snapshot("S1")
        assertEquals(DiagnosticErrorKind.MALFORMED_RESPONSE, malformed.capabilitiesError?.kind)

        val legacyEmpty = DiagnosticsRepository(
            FakeDiagnosticsGateway(onTelemetry = { _, _ ->
                RpcResult.Ok(body("""{"version":1,"endpoints":[]}"""))
            }),
        ).snapshot("S1")
        assertNull(legacyEmpty.capabilitiesError)
        assertTrue(legacyEmpty.capabilitiesConfirmedEmpty)
        assertTrue(legacyEmpty.endpoints.values.all { it == TelemetryEndpointResult.Unsupported })

        val optInGateway = FakeDiagnosticsGateway(onTelemetry = { endpoint, _ ->
            when (endpoint) {
                "host/diagnosticCapabilities" -> RpcResult.Ok(
                    body("""{"version":1,"endpoints":[],"endpointStates":{"host/healthSnapshot":"available"}}"""),
                )
                else -> error("Must not call endpoint omitted from endpoints[]: $endpoint")
            }
        })
        val optInSnap = DiagnosticsRepository(optInGateway).snapshot("S1")
        assertEquals(TelemetryEndpointResult.Unsupported, optInSnap.endpoints["host/healthSnapshot"])
        assertEquals(listOf("host/diagnosticCapabilities"), optInGateway.telemetryCalls.map { it.first })

        val unknownStateSnap = DiagnosticsRepository(
            FakeDiagnosticsGateway(onTelemetry = { endpoint, _ ->
                when (endpoint) {
                    "host/diagnosticCapabilities" -> RpcResult.Ok(
                        body("""{"version":1,"endpoints":["host/benchmarkSummary"]}"""),
                    )
                    "host/benchmarkSummary" -> RpcResult.Ok(
                        body("""{"state":"error","reason":"benchmark-pairs-invalid"}"""),
                    )
                    else -> error("Unexpected endpoint=$endpoint")
                }
            }),
        ).snapshot("S1")
        val benchErr = unknownStateSnap.endpoints["host/benchmarkSummary"] as? TelemetryEndpointResult.Failed
        assertNotNull(benchErr)
        assertTrue(benchErr!!.error.message.contains("laporan performa", ignoreCase = true))

        val futureStateSnap = DiagnosticsRepository(
            FakeDiagnosticsGateway(onTelemetry = { endpoint, _ ->
                when (endpoint) {
                    "host/diagnosticCapabilities" -> RpcResult.Ok(
                        body("""{"version":1,"endpoints":["host/healthSnapshot"]}"""),
                    )
                    "host/healthSnapshot" -> RpcResult.Ok(body("""{"state":"degraded-future"}"""))
                    else -> error("Unexpected endpoint=$endpoint")
                }
            }),
        ).snapshot("S1")
        val futureErr = futureStateSnap.endpoints["host/healthSnapshot"] as? TelemetryEndpointResult.Failed
        assertEquals(DiagnosticErrorKind.MALFORMED_RESPONSE, futureErr?.error?.kind)
    }
}
