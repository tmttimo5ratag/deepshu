package com.labteto.dshmobile.conformance

import com.labteto.dshmobile.core.wire.RpcResult
import com.labteto.dshmobile.core.wire.dto.SecurityEntryState
import com.labteto.dshmobile.core.wire.dto.SessionCreateRequest
import com.labteto.dshmobile.core.wire.dto.SessionSummary
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test

/** The preset chip's list-row source, checked against the harness rather than a hand-written row. */
class AgentPresetConformanceTest {

    private lateinit var harness: HarnessProcess
    private lateinit var client: HarnessClient

    @Before
    fun boot() {
        assumeTrue("no built harness checkout; see HarnessProcess", HarnessProcess.available())
        harness = HarnessProcess.start()
        client = HarnessClient(harness)
    }

    @After
    fun stop() {
        if (this::client.isInitialized) client.close()
        if (this::harness.isInitialized) harness.close()
    }

    private suspend fun row(sessionId: String): SessionSummary {
        val listed = client.api.sessionList()
        val items = (listed as? RpcResult.Ok)?.value?.items ?: error("session/list failed: $listed")
        return items.single { it.sessionId == sessionId }
    }

    @Test
    fun `a blank session reports its current agent preset only through the list projection`() = runBlocking {
        val listed = client.api.agentPresetList()
        val roster = (listed as? RpcResult.Ok)?.value ?: error("agentPresets/list failed: $listed")
        assumeTrue("agentPresets/list returned an empty roster", roster.presets.isNotEmpty())
        assumeTrue("agent preset mode selection is disabled on this harness", roster.modeSelectionEnabled)
        val presetIds = roster.presets.map { it.id }.toSet()

        val created = client.api.sessionCreate(SessionCreateRequest(cwd = harness.workspacePath))
        val sessionId = (created as? RpcResult.Ok)?.value?.sessionId
            ?: error("could not create a blank session: $created")

        // Issue #45 escaped mocks because none sent the projection-only shape session/list uses.
        val initial = row(sessionId)
        assertTrue("a newly created session must be blank", initial.blank)
        assertNull("session/list has no top-level agentPreset", initial.agentPreset)
        assertNotNull("the blank session must publish its effective preset", initial.agentPresetEffective)
        assertTrue("preset ${initial.agentPresetEffective} is not in $presetIds", initial.agentPresetEffective in presetIds)
        assertEquals(
            initial.projections?.values?.get("agentPreset")?.jsonPrimitive?.content,
            initial.agentPresetEffective,
        )

        // Changing a blank session advances the projection, not its immutable creation header.
        val alternative = roster.presets.firstOrNull { it.id != initial.agentPresetEffective && it.broken == null }
        if (alternative != null) {
            // A web-profile host gates the security preset behind the first-entry acknowledgement
            // (backend agent-preset-registry index.ts:407-418). Run the handshake the client UI
            // would run before selecting, so the existing assertions below stay untouched.
            val entryState = client.api.securityEntryState()
            if ((entryState as? RpcResult.Ok)?.value?.let { it.required && alternative.id == it.preset } == true) {
                val acknowledged = acknowledgeSecurityEntry(sessionId)
                assertTrue("security entry handshake failed: $acknowledged", acknowledged)
            }
            val selected = client.api.agentPresetSelect(sessionId, alternative.id)
            assertTrue("agentPresets/select failed: $selected", selected is RpcResult.Ok)
            val changed = row(sessionId)
            assertTrue("selecting a preset must leave the session blank", changed.blank)
            assertNull("selection must not introduce a top-level agentPreset", changed.agentPreset)
            assertEquals(alternative.id, changed.agentPresetEffective)
            assertEquals(alternative.id, changed.projections?.values?.get("agentPreset")?.jsonPrimitive?.content)
        }
    }

    /**
     * Run the full first-entry handshake for [sessionId]: begin the challenge, wait out its
     * reading interval, and confirm with the exact declaration the challenge issued.
     *
     * Returns whether the Host lifetime now reports `acknowledged`. A single pass is enough for
     * the suite: the acknowledgement covers every later selection of this Host launch.
     */
    private suspend fun acknowledgeSecurityEntry(sessionId: String): Boolean {
        val state = (client.api.securityEntryState() as? RpcResult.Ok)?.value ?: return false
        if (!state.required || state.acknowledged) return state.acknowledged

        val challenge = when (
            val begun = client.api.beginSecurityEntry(sessionId, "en")
        ) {
            is RpcResult.Ok -> begun.value
            is RpcResult.Err -> return false
        }
        // The Host checks elapsed wall time against waitMs, so sleeping past it is the only way
        // through; read the remaining budget from a too-early confirm instead of guessing.
        var remaining = challenge.waitMs
        while (remaining > 0) {
            delay(remaining.coerceAtMost(SecurityEntryWaitPollMs))
            when (val probe = client.api.confirmSecurityEntry(challenge.id, sessionId, challenge.declaration)) {
                is RpcResult.Ok -> return probe.value.acknowledged
                is RpcResult.Err ->
                    remaining = probe.error.details.jsonObject["remainingMs"]?.jsonPrimitive?.longOrNull ?: 0L
            }
        }
        val confirmed = client.api.confirmSecurityEntry(challenge.id, sessionId, challenge.declaration)
        return (confirmed as? RpcResult.Ok)?.value?.acknowledged == true
    }

    @Test
    fun `security entry handshake gates a blank session`() = runBlocking {
        val state = (client.api.securityEntryState() as? RpcResult.Ok)?.value
            ?: return@runBlocking assumeTrue("securityEntryState unavailable on this harness", false)
        assumeTrue("this harness does not require the first-entry acknowledgement", state.required)

        val created = client.api.sessionCreate(SessionCreateRequest(cwd = harness.workspacePath))
        val sessionId = (created as? RpcResult.Ok)?.value?.sessionId
            ?: error("could not create a blank session: $created")

        // Selecting the security preset before any acknowledgement must be refused.
        val rejected = client.api.agentPresetSelect(sessionId, state.preset)
        assertTrue("select must fail with security-entry/required: $rejected", rejected is RpcResult.Err)
        assertEquals("security-entry/required", (rejected as RpcResult.Err).error.code)

        // Confirming immediately must be refused while the reading interval is still running.
        val challenge = when (val begun = client.api.beginSecurityEntry(sessionId, "en")) {
            is RpcResult.Ok -> begun.value
            is RpcResult.Err -> error("beginSecurityEntry failed: $begun")
        }
        val early = client.api.confirmSecurityEntry(challenge.id, sessionId, challenge.declaration)
        when (early) {
            is RpcResult.Err -> assertEquals("security-entry/wait", early.error.code)
            is RpcResult.Ok -> assertTrue(challenge.waitMs == 0L)
        }
        if (early is RpcResult.Err) {
            // After the reading interval the same challenge confirms and unlocks selection; the
            // server's remainingMs is the only clock that matters, so poll with real confirms.
            var remaining = early.error.details.jsonObject["remainingMs"]?.jsonPrimitive?.longOrNull
                ?: challenge.waitMs
            var confirmed: RpcResult.Ok<SecurityEntryState>? = null
            while (remaining > 0 && confirmed == null) {
                delay(remaining.coerceAtMost(SecurityEntryWaitPollMs))
                when (val probe = client.api.confirmSecurityEntry(challenge.id, sessionId, challenge.declaration)) {
                    is RpcResult.Ok -> confirmed = probe
                    is RpcResult.Err ->
                        remaining = probe.error.details.jsonObject["remainingMs"]?.jsonPrimitive?.longOrNull ?: 0L
                }
            }
            if (confirmed == null) {
                confirmed = client.api.confirmSecurityEntry(challenge.id, sessionId, challenge.declaration)
                    as? RpcResult.Ok<SecurityEntryState>
            }
            assertTrue("confirm after the wait must succeed", confirmed != null)
            assertTrue("the Host must record the acknowledgement", confirmed!!.value.acknowledged)

            val selected = client.api.agentPresetSelect(sessionId, state.preset)
            assertTrue("select after acknowledgement must succeed: $selected", selected is RpcResult.Ok)
        }
    }

    private companion object {
        /** Polling slice for waiting out the reading interval without a single long block. */
        const val SecurityEntryWaitPollMs = 500L
    }
}
