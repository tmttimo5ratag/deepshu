package com.labteto.dshmobile.ui.screens.main

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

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
    fun titleKeepsTextAndLiteralCode() {
        assertEquals("C1, C2, C4 — await", subagentTitle("**C1, C2, C4** — `await`"))
        assertEquals("C3 — 2 * 3", subagentTitle("**C3** — 2 * 3"))
        assertEquals("**literal**", subagentTitle("`**literal**`"))
        assertEquals("docs/ux", subagentTitle("docs/ux"))
    }
}
