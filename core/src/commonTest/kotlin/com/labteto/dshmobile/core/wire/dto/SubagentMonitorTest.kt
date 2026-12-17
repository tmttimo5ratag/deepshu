package com.labteto.dshmobile.core.wire.dto

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * The subagent monitor may only say what the host said.
 *
 * The harness publishes no progress percentage, so nothing here can produce one; what it does
 * publish is whether a turn is open, how long closed turns took, and whether the last closed turn
 * completed. These tests pin the three things Round I added: the timing projection is read from the
 * real wire shape, `inactive` is never reported as `completed`, and the cap is a cap rather than a
 * target.
 */
class SubagentMonitorTest {

    private fun projection(raw: String) = Json.parseToJsonElement(raw).jsonObject

    private fun child(
        id: String,
        activity: String = "inactive",
        label: String? = null,
        createdAt: Long = 0,
    ) = SubagentListEntry.ChildContinuable(
        id = id, activity = activity, hasChildren = false, label = label ?: id, createdAt = createdAt,
    )

    // ------------------------------------------------------------------ timing projection

    @Test
    fun `an absent projection has no timing rather than a zero`() {
        assertNull(subagentTimingFrom(null))
        assertNull(subagentTimingFrom(projection("""{}""")))
        assertNull(subagentTimingFrom(projection("""{"other":1}""")))
    }

    @Test
    fun `a settled-only projection reports the accumulated time and no open turn`() {
        val timing = subagentTimingFrom(projection("""{"subagentTiming":{"settledMs":4200}}"""))
        assertEquals(4200L, timing?.settledMs)
        assertNull(timing?.active)
        assertFalse(timing?.working ?: true)
        assertEquals(4200L, timing?.elapsedMs(now = 99_999))
    }

    @Test
    fun `an open turn adds its own elapsed time to the settled total`() {
        val timing = subagentTimingFrom(
            projection("""{"subagentTiming":{"settledMs":1000,"active":{"since":5000,"through":6000}}}"""),
        )
        assertTrue(timing?.working ?: false)
        assertEquals(4000L, timing?.elapsedMs(now = 8000))
    }

    @Test
    fun `a clock that went backwards never yields a negative duration`() {
        val timing = subagentTimingFrom(
            projection("""{"subagentTiming":{"settledMs":1000,"active":{"since":9000,"through":9000}}}"""),
        )
        assertEquals(1000L, timing?.elapsedMs(now = 100))
    }

    @Test
    fun `an open turn without a start is ignored rather than read as epoch zero`() {
        val timing = subagentTimingFrom(
            projection("""{"subagentTiming":{"settledMs":50,"active":{"through":6000}}}"""),
        )
        assertEquals(50L, timing?.settledMs)
        assertNull(timing?.active)
    }

    @Test
    fun `lastTurnCompleted is read as three states, not two`() {
        assertNull(subagentTimingFrom(projection("""{"subagentTiming":{"settledMs":1}}"""))?.lastTurnCompleted)
        assertEquals(
            true,
            subagentTimingFrom(projection("""{"subagentTiming":{"lastTurnCompleted":true}}"""))?.lastTurnCompleted,
        )
        assertEquals(
            false,
            subagentTimingFrom(projection("""{"subagentTiming":{"lastTurnCompleted":false}}"""))?.lastTurnCompleted,
        )
    }

    // ------------------------------------------------------------------ state resolution

    @Test
    fun `a running child is working whatever the timing says`() {
        assertEquals(SubagentState.WORKING, subagentState("running", null))
        assertEquals(SubagentState.WORKING, subagentState("active", null))
        assertEquals(SubagentState.WORKING, subagentState("running", SubagentTiming(lastTurnCompleted = true)))
    }

    @Test
    fun `inactive is not completed`() {
        // The point of the whole type: the host's word for "no resident session" says nothing about
        // whether the work finished, so with no timing the answer is idle, not finished.
        assertEquals(SubagentState.IDLE, subagentState("inactive", null))
        assertEquals(SubagentState.IDLE, subagentState(null, null))
    }

    @Test
    fun `a completed last turn is finished and a failed one is stopped`() {
        assertEquals(
            SubagentState.FINISHED,
            subagentState("inactive", SubagentTiming(lastTurnCompleted = true)),
        )
        assertEquals(
            SubagentState.STOPPED,
            subagentState("inactive", SubagentTiming(lastTurnCompleted = false)),
        )
    }

    @Test
    fun `an open turn outranks a stale completion flag`() {
        val timing = SubagentTiming(
            active = SubagentTiming.ActiveTurn(since = 10, through = 20),
            lastTurnCompleted = true,
        )
        assertEquals(SubagentState.WORKING, subagentState("inactive", timing))
    }

    // ------------------------------------------------------------------ summary and cap

    @Test
    fun `the summary counts working children against the host cap`() {
        val entries = listOf(
            child("a", activity = "running"),
            child("b", activity = "running"),
            child("c", activity = "inactive"),
        )
        val summary = subagentSummary(entries, limit = 8)
        assertEquals(2, summary.working)
        assertEquals(3, summary.total)
        assertEquals(8, summary.limit)
        assertFalse(summary.atLimit)
    }

    @Test
    fun `a cap of zero working children is not a target`() {
        val summary = subagentSummary(emptyList(), limit = 8)
        assertEquals(0, summary.working)
        assertEquals(0, summary.total)
        assertEquals(8, summary.limit)
    }

    @Test
    fun `the cap is reached only when the working count reaches it`() {
        val entries = (1..4).map { child("w$it", activity = "running") }
        assertTrue(subagentSummary(entries, limit = 4).atLimit)
        assertFalse(subagentSummary(entries, limit = 5).atLimit)
        // An unreadable cap cannot be "reached": the sheet then shows the count alone.
        assertFalse(subagentSummary(entries, limit = null).atLimit)
    }

    @Test
    fun `diagnostics are not counted as children`() {
        val entries = listOf(
            child("a", activity = "running"),
            SubagentListEntry.Diagnostic(id = "d", reason = "corrupt"),
        )
        val summary = subagentSummary(entries, limit = 8)
        assertEquals(1, summary.working)
        assertEquals(1, summary.total)
    }

    @Test
    fun `an unknown row is neither running nor counted`() {
        val unknown = UnknownSubagentListEntry(kind = "future", raw = Json.parseToJsonElement("{}"))
        assertFalse(subagentIsRunning(unknown))
        assertEquals(0, subagentSummary(listOf(unknown), limit = 4).total)
    }

    // ------------------------------------------------------------------ catalog carries the facts

    @Test
    fun `the catalog mapping keeps the creation time and the label`() {
        val catalog = Json.parseToJsonElement(
            """[
              {"id":"s1","createdAt":1700000000000,"mode":"continuable","label":"reviewer","name":"agent-1"},
              {"id":"s2","createdAt":1700000001000,"mode":"one-shot","label":"scan"},
              {"id":"s3","createdAt":1700000002000,"mode":"external","name":"ext"}
            ]""",
        )
        val entries = subagentEntriesFromCatalog(catalog) { false }.orEmpty()
        assertEquals(3, entries.size)
        assertEquals(1_700_000_000_000L, subagentCreatedAt(entries[0]))
        assertEquals("reviewer", subagentLabelText(entries[0]))
        assertEquals("agent-1", subagentEntryName(entries[0]))
        assertEquals(1_700_000_001_000L, subagentCreatedAt(entries[1]))
        assertEquals("scan", subagentLabelText(entries[1]))
        assertEquals(1_700_000_002_000L, subagentCreatedAt(entries[2]))
        assertNull(subagentLabelText(entries[2]))
        assertEquals("ext", subagentEntryName(entries[2]))
    }

    @Test
    fun `a row without a creation time reports none rather than epoch zero`() {
        val catalog = Json.parseToJsonElement("""[{"id":"s1","mode":"one-shot"}]""")
        val entries = subagentEntriesFromCatalog(catalog) { false }.orEmpty()
        assertNull(subagentCreatedAt(entries.single()))
    }

    @Test
    fun `a diagnostic row keeps its reason for the explanation line`() {
        val diagnostic = SubagentListEntry.Diagnostic(id = "d", reason = "corrupt")
        assertEquals("corrupt", subagentDiagnosticReason(diagnostic))
        assertEquals("corrupt", subagentLabelText(diagnostic))
        assertNull(subagentDiagnosticReason(child("a")))
    }
}
