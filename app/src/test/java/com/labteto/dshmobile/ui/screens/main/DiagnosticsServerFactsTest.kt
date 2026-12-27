package com.labteto.dshmobile.ui.screens.main

import com.labteto.dshmobile.core.wire.RpcError
import com.labteto.dshmobile.core.wire.RpcResult
import com.labteto.dshmobile.core.wire.TransportFailure
import com.labteto.dshmobile.core.wire.TransportFailures
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * F-05: informative server fields derived from `host/diagnosticCapabilities`.
 *
 * The fixtures are all labelled SYNTHETIC-FIXTURE so it is obvious in the report that nothing here
 * came from a live host. The central guarantee being tested is the whitelist: arbitrary extra keys
 * on the host must never reach the rendered facts.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class DiagnosticsServerFactsTest {

    private fun body(text: String): JsonObject = Json.parseToJsonElement(text).jsonObject

    /** All six whitelisted keys, exercising string, boolean, and number values at once. */
    private val SYNC_FIXTURE: String = """
        {"version":1,"endpoints":[],
         "fields":{
           "role":"lead",
           "isWorker":false,
           "monitoringOnly":true,
           "spanCount":42,
           "eventCount":7,
           "status":"ok",
           "sessionToken":"SYNTHETIC-FIXTURE-SECRET-DO-NOT-LEAK"
         }}
    """.trimIndent()

    private val EXPECTED_FACTS: List<Pair<String, String>> = listOf(
        "Peran" to "lead",
        "Mode worker" to "false",
        "Hanya pemantauan" to "true",
        "Span" to "42",
        "Event" to "7",
        "Status" to "ok",
    )

    @Test fun `whitelist extracts the six informative keys and drops everything else`() {
        val facts = body(SYNC_FIXTURE).informativeServerFacts()

        assertEquals(EXPECTED_FACTS, facts)
        // The whitelist is the privacy boundary: the synthetic secret must never survive.
        assertFalse("secret leaked into server facts: $facts", facts.any { it.first == "sessionToken" })
        assertFalse(
            "non-whitelisted value leaked: $facts",
            facts.toString().contains("SECRET") || facts.toString().contains("SYNTHETIC-FIXTURE-SECRET"),
        )
    }

    @Test fun `fields object wins over body root`() {
        val facts = body(
            """{"version":1,"endpoints":[],"fields":{"isWorker":false,"spanCount":2},"isWorker":true,"spanCount":999}""",
        ).informativeServerFacts()

        assertEquals(listOf("Mode worker" to "false", "Span" to "2"), facts)
    }

    @Test fun `falls back to body root when there is no fields object`() {
        val facts = body(
            """{"version":1,"endpoints":[],"role":"lead","monitoringOnly":true,"status":"ok"}""",
        ).informativeServerFacts()

        assertEquals(
            listOf("Peran" to "lead", "Hanya pemantauan" to "true", "Status" to "ok"),
            facts,
        )
    }

    @Test fun `empty or blank whitelisted values are omitted`() {
        val facts = body(
            """{"version":1,"endpoints":[],"fields":{"role":"","isWorker":"  "}}""",
        ).informativeServerFacts()

        assertTrue(facts.isEmpty())
    }

    @Test fun `snapshot carries serverFacts even when no endpoint is active`() = runTest {
        val gateway = object : DiagnosticsRpcGateway {
            override fun isCurrent(): Boolean = true
            override suspend fun callDiagnostics(
                session: String,
                operation: String,
                argument: String,
            ): RpcResult<String> = RpcResult.Ok("""{"mode":"off","rows":[]}""")

            override suspend fun callTelemetry(endpoint: String, session: String): RpcResult<kotlinx.serialization.json.JsonElement> =
                if (endpoint == "host/diagnosticCapabilities") {
                    RpcResult.Ok(body(SYNC_FIXTURE))
                } else {
                    RpcResult.Err(RpcError("forbidden", "blocked", TransportFailures.details(TransportFailure.TRUST_FENCE, 403)))
                }
        }

        val snap = DiagnosticsRepository(gateway).snapshot("S1")

        assertEquals(EXPECTED_FACTS, snap.serverFacts)
        assertTrue(snap.capabilitiesConfirmedEmpty)
        assertFalse("secret leaked through snapshot: ${snap.serverFacts}", snap.serverFacts.toString().contains("SECRET"))
    }

    @Test fun `snapshot stays empty and error-free when capabilities has no informative fields and no endpoints`() = runTest {
        val gateway = object : DiagnosticsRpcGateway {
            override fun isCurrent(): Boolean = true
            override suspend fun callDiagnostics(
                session: String,
                operation: String,
                argument: String,
            ): RpcResult<String> = RpcResult.Ok("""{"mode":"off","rows":[]}""")

            override suspend fun callTelemetry(endpoint: String, session: String): RpcResult<kotlinx.serialization.json.JsonElement> =
                if (endpoint == "host/diagnosticCapabilities") {
                    RpcResult.Ok(body("""{"version":1,"endpoints":[]}"""))
                } else {
                    RpcResult.Err(RpcError("forbidden", "blocked", TransportFailures.details(TransportFailure.TRUST_FENCE, 403)))
                }
        }

        val snap = DiagnosticsRepository(gateway).snapshot("S1")

        assertTrue(snap.serverFacts.isEmpty())
        assertTrue(snap.capabilitiesConfirmedEmpty)
        assertEquals(null, snap.capabilitiesError)
    }
}
