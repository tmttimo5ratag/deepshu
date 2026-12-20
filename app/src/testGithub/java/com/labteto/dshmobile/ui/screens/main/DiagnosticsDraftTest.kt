package com.labteto.dshmobile.ui.screens.main

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DiagnosticsDraftTest {
    @Test fun onlyCorrectedLeadRefusalsWithEvidenceCanMoveToTheEditor() {
        val draft = DiagnosticsDraft("e3").edit("  Perbaiki judul  ")
        fun proposal(event: String = "e3", lead: Boolean = true, conflict: String? = "2 → 8",
                     result: String = "suspected_refusal", corrected: Boolean = true) =
            draft.proposal(event, lead, conflict, result, corrected)
        assertEquals("Klarifikasi untuk percobaan e3. Perbaiki judul", proposal())
        assertEquals(proposal(), proposal(result = "explicit_refusal"))
        assertNull(proposal(event = "e4"))
        assertNull(proposal(lead = false))
        assertNull(proposal(corrected = false))
        assertNull(proposal(conflict = null))
        assertNull(proposal(result = "operational_error"))
    }

    @Test fun freshEditorStartsEmptyAfterDiscardAndInputIsBounded() {
        val old = DiagnosticsDraft("e1").edit("x".repeat(2100))
        assertEquals(2000, old.text.length)
        val fresh = DiagnosticsDraft(old.event)
        assertNull(fresh.proposal("e1", true, "1 → 2", "explicit_refusal", true))
    }
}
