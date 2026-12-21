package com.labteto.dshmobile.ui.screens.main

import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Test

class DiagnosticsDashboardTest {
    private fun body(text: String) = Json.parseToJsonElement(text).jsonObject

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
}
