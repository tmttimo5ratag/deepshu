package com.labteto.dshmobile.ui.screens.main

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalTextToolbar
import androidx.compose.ui.platform.TextToolbar
import androidx.compose.ui.platform.TextToolbarStatus
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/**
 * DIAGNOSTIC PROBE — not an acceptance test, and not a replacement for any existing test.
 *
 * It answers one question with a device in hand: does a bare `SelectionContainer` around a plain
 * text, in this Compose version, route a long press to `LocalTextToolbar.showMenu`? If it does, the
 * transcript's failing assertions are about the transcript. If it does not, the RecordingToolbar
 * mechanism those tests rest on is not observable on this Compose and the failure is in the harness,
 * not the app. Nothing here weakens an assertion: it measures the platform, and the answer is
 * printed as well as asserted.
 */
class SelectionMechanismProbeTest {
    @get:Rule val compose = createComposeRule()

    private class RecordingToolbar : TextToolbar {
        var shown = false
        var shows = 0
        override val status: TextToolbarStatus
            get() = if (shown) TextToolbarStatus.Shown else TextToolbarStatus.Hidden
        override fun hide() { shown = false }
        override fun showMenu(
            rect: Rect,
            onCopyRequested: (() -> Unit)?,
            onPasteRequested: (() -> Unit)?,
            onCutRequested: (() -> Unit)?,
            onSelectAllRequested: (() -> Unit)?,
        ) {
            shown = true
            shows++
        }
    }

    private val toolbar = RecordingToolbar()
    private val line = "Plain selectable prose, no links, no pills."

    @Test
    fun aBareSelectionContainerLongPressReachesTheTextToolbar() {
        compose.setContent {
            CompositionLocalProvider(LocalTextToolbar provides toolbar) {
                Column {
                    SelectionContainer {
                        BasicText(line)
                    }
                }
            }
        }
        compose.waitForIdle()

        compose.onNodeWithText(line).performTouchInput { longClick() }
        compose.waitForIdle()

        InstrumentationRegistry.getInstrumentation().sendStatus(
            2,
            android.os.Bundle().apply {
                putString("probe", "mechanism")
                putBoolean("toolbar_shown", toolbar.shown)
                putInt("show_menu_calls", toolbar.shows)
            },
        )
        assertTrue(
            "PROBE FAILED: a bare SelectionContainer long press did not reach LocalTextToolbar " +
                "(showMenu calls=${toolbar.shows}) — the fake toolbar is not observable on this " +
                "Compose, so RecordingToolbar-based assertions cannot be used as evidence here.",
            toolbar.shown,
        )
    }
}
