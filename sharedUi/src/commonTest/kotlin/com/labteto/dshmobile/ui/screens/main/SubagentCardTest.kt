package com.labteto.dshmobile.ui.screens.main

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import com.labteto.dshmobile.core.session.AssistantMessageNode
import com.labteto.dshmobile.core.session.ChatBlock
import com.labteto.dshmobile.core.session.EventFold
import com.labteto.dshmobile.core.session.SessionEventEnvelope
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

class SubagentCardTest {
    @Test
    fun closedCardIgnoresFollowUpdatesUntilTappedAgain() {
        val open = SubagentDisclosure().toggle("a", null)
        assertEquals("a", open.selected(null))
        val closed = open.toggle("a", "a")
        assertNull(closed.selected(null))
        assertNull(closed.selected("a"))
        assertEquals("a", closed.toggle("a", "a").selected(null))
    }

    @Test
    fun externalOpenAndSwitchIgnoreStaleSnapshots() {
        val initial = SubagentDisclosure()
        assertEquals("a", initial.selected("a"))
        assertNull(initial.toggle("a", "a").selected("a"))
        val switched = initial.toggle("b", "a")
        assertEquals("b", switched.selected("a"))
        assertNull(switched.toggle("b", "a").selected("b"))
    }

    @Test
    fun duplicateTapAfterCollapseDoesNotReopenOrBlockAnotherChild() {
        val closed = SubagentDisclosure().collapse("a", 1_000L)
        assertNull(closed.selected("a"))
        assertEquals(false, closed.canOpen("a", 1_000L))
        assertEquals(false, closed.canOpen("a", 1_299L))
        assertEquals(true, closed.canOpen("b", 1_010L))
        assertEquals(true, closed.canOpen("a", 1_300L))
    }

    @Test
    fun streamingRowKeySurvivesRefoldsWhenSyntheticSequenceChanges() {
        fun row(seq: Long) = AssistantMessageNode(
            seq = seq,
            messageId = null,
            turn = 3,
            step = 2,
            blocks = listOf(ChatBlock(kind = "text", text = "partial")),
            streaming = true,
        )

        assertEquals(subagentTranscriptItemKey(row(100)), subagentTranscriptItemKey(row(104)))
        assertEquals("event:100", subagentTranscriptItemKey(row(100).copy(streaming = false)))
    }

    @Test
    fun transcriptEventSimulationKeepsUniqueKeysAt100500And1000Rows() {
        for (count in listOf(100, 500, 1_000)) {
            val events = (0 until count).map { index ->
                val seq = index.toLong()
                SessionEventEnvelope(
                    type = "tool/call",
                    seq = seq,
                    time = seq,
                    data = buildJsonObject {
                        put("callId", "call-$index")
                        put("name", "inspect")
                        put("arguments", "{}")
                        put("turn", 1)
                        put("step", index)
                    },
                )
            }
            val nodes = EventFold("subagent-$count").fold(events).nodes
            val keys = nodes.map(::subagentTranscriptItemKey)

            assertEquals(count, nodes.size)
            assertEquals(count, keys.distinct().size)
        }
    }

    @Test
    fun titleKeepsTextAndLiteralCode() {
        assertEquals("C1, C2, C4 — await", subagentTitle("**C1, C2, C4** — `await`"))
        assertEquals("C3 — 2 * 3", subagentTitle("**C3** — 2 * 3"))
        assertEquals("**literal**", subagentTitle("`**literal**`"))
        assertEquals("docs/ux", subagentTitle("docs/ux"))
    }
}
