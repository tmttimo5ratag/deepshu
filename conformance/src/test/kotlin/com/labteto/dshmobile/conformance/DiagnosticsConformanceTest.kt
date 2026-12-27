package com.labteto.dshmobile.conformance

import com.labteto.dshmobile.core.wire.RpcResult
import com.labteto.dshmobile.core.wire.dto.SessionCreateRequest
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import java.time.Instant
import java.time.temporal.ChronoUnit

/**
 * Isolated Android `:core` client <-> live backend conformance E2E for DSHU diagnostics telemetry,
 * F-01..F-04/F-06 wire contracts, and legacy `session/diagnostics` continuity.
 */
class DiagnosticsConformanceTest {

    @Test
    fun `live backend diagnostics endpoints serve synthetic guardian, benchmark, orchestration, trace and session diagnostics`() = runBlocking {
        assumeTrue("no built harness checkout; see HarnessProcess", HarnessProcess.available())

        val tempDir = createTempDir("dsh-diag-e2e")
        val nowIso = Instant.now().truncatedTo(ChronoUnit.SECONDS).toString()
        val nowEpoch = Instant.now().epochSecond
        try {
            val guardianFile = File(tempDir, "guardian-state.json").apply {
                writeText(
                    """
                    {
                      "schema": "shu-adaptive-control/v1",
                      "guardian_state": "CRITICAL",
                      "monitoring_only": true,
                      "timestamp": "$nowIso",
                      "timestamp_epoch": $nowEpoch,
                      "memory_available_bytes": 536870912,
                      "memory_psi_some": 1.25,
                      "memory_psi_full": 0.0,
                      "oom_kill_total": 0
                    }
                    """.trimIndent(),
                )
            }
            val benchFile = File(tempDir, "bench-summary.json").apply {
                writeText(
                    """
                    {
                      "commit": "f06-e2e-synthetic",
                      "timestamp": "$nowIso",
                      "classification": "paired-shu-trace",
                      "pairs": 1,
                      "pairedP95Ms": 0,
                      "signedPeakDeltaBytes": 0,
                      "verdict": "within-budget",
                      "secretPath": "/tmp/must-never-leak"
                    }
                    """.trimIndent(),
                )
            }

            HarnessProcess.start(
                extraEnv = mapOf(
                    "DSHU_GUARDIAN_STATE_FILE" to guardianFile.absolutePath,
                    "DSHU_BENCHMARK_SUMMARY_FILE" to benchFile.absolutePath,
                ),
            ).use { harness ->
                HarnessClient(harness).use { client ->
                    val caps = callObj(client, "host/diagnosticCapabilities", buildJsonObject {})
                    assertEquals(1, caps["version"]?.jsonPrimitive?.intOrNull)
                    assertEquals(true, caps["monitoringOnly"]?.jsonPrimitive?.booleanOrNull)
                    val endpoints = caps["endpoints"]?.jsonArray?.map { it.jsonPrimitive.content }.orEmpty()
                    assertTrue("expected host/healthSnapshot in $caps", endpoints.contains("host/healthSnapshot"))
                    assertTrue("expected host/benchmarkSummary in $caps", endpoints.contains("host/benchmarkSummary"))
                    val endpointStates = caps["endpointStates"]?.jsonObject
                    assertEquals("available", endpointStates?.get("host/healthSnapshot")?.jsonPrimitive?.content)
                    assertEquals("available", endpointStates?.get("host/benchmarkSummary")?.jsonPrimitive?.content)

                    val health = callObj(client, "host/healthSnapshot", buildJsonObject {})
                    assertEquals("ok", health["state"]?.jsonPrimitive?.content)
                    assertEquals("CRITICAL", health["status"]?.jsonPrimitive?.content)
                    assertEquals(true, health["monitoringOnly"]?.jsonPrimitive?.booleanOrNull)
                    assertFalse(health.toString().contains(guardianFile.absolutePath))

                    val bench = callObj(client, "host/benchmarkSummary", buildJsonObject {})
                    assertEquals("ok", bench["state"]?.jsonPrimitive?.content)
                    assertEquals(1, bench["pairs"]?.jsonPrimitive?.intOrNull)
                    assertEquals(0, bench["pairedP95Ms"]?.jsonPrimitive?.intOrNull)
                    assertEquals(0, bench["signedPeakDeltaBytes"]?.jsonPrimitive?.intOrNull)
                    assertFalse(bench.toString().contains("must-never-leak"))
                    assertFalse(bench.toString().contains(benchFile.absolutePath))

                    val created = client.api.sessionCreate(SessionCreateRequest(cwd = harness.workspacePath))
                    assertTrue("session/create failed: $created", created is RpcResult.Ok)
                    val sessionId = (created as RpcResult.Ok).value.sessionId

                    val orch = callObj(
                        client,
                        "session/orchestrationStatus",
                        buildJsonObject { put("sessionId", sessionId) },
                    )
                    assertEquals("ok", orch["state"]?.jsonPrimitive?.content)
                    assertEquals(sessionId, orch["sessionId"]?.jsonPrimitive?.content)

                    val trace = callObj(
                        client,
                        "session/traceSummary",
                        buildJsonObject { put("sessionId", sessionId) },
                    )
                    assertEquals(sessionId, trace["sessionId"]?.jsonPrimitive?.content)
                    assertTrue(trace["state"]?.jsonPrimitive?.content in setOf("empty", "disabled", "unavailable", "ok"))

                    val missing = "00000000-0000-4000-8000-000000000000"
                    val missingOrch = callObj(
                        client,
                        "session/orchestrationStatus",
                        buildJsonObject { put("sessionId", missing) },
                    )
                    assertEquals("unavailable", missingOrch["state"]?.jsonPrimitive?.content)
                    assertEquals("session-not-found", missingOrch["reason"]?.jsonPrimitive?.content)

                    val diagRes = client.api.call(
                        "session/diagnostics",
                        buildJsonObject {
                            put("sessionId", sessionId)
                            put("operation", "bundle")
                            put("argument", "")
                        },
                        String.serializer(),
                    )
                    assertTrue("session/diagnostics failed: $diagRes", diagRes is RpcResult.Ok)

                    // F-06 boundary check over real HTTP: updating bench file to pairs: 0 must return error state.
                    benchFile.writeText(
                        """
                        {
                          "commit": "f06-e2e-zero-pairs",
                          "pairs": 0,
                          "pairedP95Ms": 1.0,
                          "verdict": "within-budget"
                        }
                        """.trimIndent(),
                    )
                    val invalidBench = callObj(client, "host/benchmarkSummary", buildJsonObject {})
                    assertEquals("error", invalidBench["state"]?.jsonPrimitive?.content)
                    assertEquals("benchmark-pairs-invalid", invalidBench["reason"]?.jsonPrimitive?.content)

                    // Unauthenticated caller must be denied on host/* diagnostics.
                    val anonCaps = client.anonymous().call("host/diagnosticCapabilities", buildJsonObject {}, JsonElement.serializer())
                    assertTrue("unauthenticated call unexpectedly succeeded: $anonCaps", anonCaps is RpcResult.Err)
                }
            }
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun `telemetry kill-switch exposes disabled endpointStates over real wire`() = runBlocking {
        assumeTrue("no built harness checkout; see HarnessProcess", HarnessProcess.available())

        HarnessProcess.start(
            extraEnv = mapOf("DSHU_DIAGNOSTICS_TELEMETRY" to "0"),
        ).use { harness ->
            HarnessClient(harness).use { client ->
                val caps = callObj(client, "host/diagnosticCapabilities", buildJsonObject {})
                assertTrue(caps["endpoints"]?.jsonArray?.isEmpty() == true)
                val endpointStates = caps["endpointStates"]?.jsonObject
                assertEquals("disabled", endpointStates?.get("host/healthSnapshot")?.jsonPrimitive?.content)
                assertEquals("disabled", endpointStates?.get("host/benchmarkSummary")?.jsonPrimitive?.content)
                assertEquals("disabled", endpointStates?.get("session/traceSummary")?.jsonPrimitive?.content)
                assertEquals("disabled", endpointStates?.get("session/orchestrationStatus")?.jsonPrimitive?.content)

                val health = callObj(client, "host/healthSnapshot", buildJsonObject {})
                assertEquals("disabled", health["state"]?.jsonPrimitive?.content)
            }
        }
    }

    @Test
    fun `unconfigured, stale and invalid-pair states surface explicit reasons without faking values`() = runBlocking {
        assumeTrue("no built harness checkout; see HarnessProcess", HarnessProcess.available())

        val tempDir = createTempDir("dsh-diag-stale-e2e")
        val oldEpoch = Instant.now().minus(1, ChronoUnit.HOURS).epochSecond
        val oldIso = Instant.ofEpochSecond(oldEpoch).truncatedTo(ChronoUnit.SECONDS).toString()
        try {
            val guardianFile = File(tempDir, "guardian-stale.json").apply {
                writeText(
                    """
                    {
                      "schema": "shu-adaptive-control/v1",
                      "guardian_state": "WARNING",
                      "monitoring_only": true,
                      "timestamp": "$oldIso",
                      "timestamp_epoch": $oldEpoch,
                      "stale_threshold_sec": 60,
                      "memory_available_bytes": 1073741824,
                      "oom_kill_total": 1
                    }
                    """.trimIndent(),
                )
            }
            val benchFile = File(tempDir, "bench-negative.json").apply {
                writeText(
                    """
                    {
                      "commit": "f06-e2e-negative",
                      "timestamp": "$oldIso",
                      "classification": "paired-shu-trace",
                      "pairs": -2,
                      "pairedP95Ms": 5.0,
                      "signedPeakDeltaBytes": 128,
                      "verdict": "within-budget"
                    }
                    """.trimIndent(),
                )
            }

            // 1) Completely unconfigured host (legacy-like/empty paths) reports unavailable cleanly.
            HarnessProcess.start().use { unconfiguredHarness ->
                HarnessClient(unconfiguredHarness).use { client ->
                    val caps = callObj(client, "host/diagnosticCapabilities", buildJsonObject {})
                    assertEquals(true, caps["monitoringOnly"]?.jsonPrimitive?.booleanOrNull)
                    val health = callObj(client, "host/healthSnapshot", buildJsonObject {})
                    assertEquals("unavailable", health["state"]?.jsonPrimitive?.content)
                    assertEquals("guardian-not-configured", health["reason"]?.jsonPrimitive?.content)
                    val bench = callObj(client, "host/benchmarkSummary", buildJsonObject {})
                    assertEquals("unavailable", bench["state"]?.jsonPrimitive?.content)
                    assertEquals("benchmark-summary-not-configured", bench["reason"]?.jsonPrimitive?.content)
                }
            }

            // 2) Stale Guardian + negative benchmark pairs over real HTTP.
            HarnessProcess.start(
                extraEnv = mapOf(
                    "DSHU_GUARDIAN_STATE_FILE" to guardianFile.absolutePath,
                    "DSHU_BENCHMARK_SUMMARY_FILE" to benchFile.absolutePath,
                    "DSHU_BENCHMARK_MAX_AGE_SEC" to "60",
                ),
            ).use { harness ->
                HarnessClient(harness).use { client ->
                    val staleHealth = callObj(client, "host/healthSnapshot", buildJsonObject {})
                    assertEquals("stale", staleHealth["state"]?.jsonPrimitive?.content)
                    assertEquals(true, staleHealth["stale"]?.jsonPrimitive?.booleanOrNull)
                    assertTrue((staleHealth["ageSeconds"]?.jsonPrimitive?.intOrNull ?: 0) >= 60)
                    assertEquals(true, staleHealth["monitoringOnly"]?.jsonPrimitive?.booleanOrNull)

                    val negBench = callObj(client, "host/benchmarkSummary", buildJsonObject {})
                    assertEquals("error", negBench["state"]?.jsonPrimitive?.content)
                    assertEquals("benchmark-pairs-invalid", negBench["reason"]?.jsonPrimitive?.content)

                    // Missing / wrong session must never fabricate traces or orchestration state.
                    val missingTrace = callObj(
                        client,
                        "session/traceSummary",
                        buildJsonObject { put("sessionId", "00000000-0000-4000-8000-000000000001") },
                    )
                    assertTrue(
                        "expected disabled or unavailable for unverified session trace, got $missingTrace",
                        missingTrace["state"]?.jsonPrimitive?.content in setOf("disabled", "unavailable"),
                    )
                    val missingOrch = callObj(
                        client,
                        "session/orchestrationStatus",
                        buildJsonObject { put("sessionId", "00000000-0000-4000-8000-000000000001") },
                    )
                    assertEquals("unavailable", missingOrch["state"]?.jsonPrimitive?.content)
                    assertEquals("session-not-found", missingOrch["reason"]?.jsonPrimitive?.content)
                }
            }
        } finally {
            tempDir.deleteRecursively()
        }
    }

    private suspend fun callObj(client: HarnessClient, method: String, args: JsonObject): JsonObject {
        val result = client.api.call(method, args, JsonElement.serializer())
        assertTrue("$method returned error: $result", result is RpcResult.Ok)
        return (result as RpcResult.Ok).value.jsonObject
    }

    private fun createTempDir(prefix: String): File =
        File.createTempFile(prefix, "").let { file ->
            file.delete()
            file.mkdirs()
            file
        }
}
