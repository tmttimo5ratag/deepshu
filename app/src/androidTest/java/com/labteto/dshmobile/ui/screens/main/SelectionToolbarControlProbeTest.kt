package com.labteto.dshmobile.ui.screens.main

import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalTextToolbar
import androidx.compose.ui.platform.TextToolbar
import androidx.compose.ui.platform.TextToolbarStatus
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/**
 * DIAGNOSTIC PROBE, second round — the first round showed a long press in a bare
 * `SelectionContainer` never reaches `LocalTextToolbar` (`showMenu calls=0`), including the
 * plainest possible case with no app code involved.
 *
 * That result alone is not enough to call the harness defective. Two facts are missing, and this
 * file measures them separately:
 *
 *  - [theRecordingToolbarSeesATextFieldSelection] — POSITIVE CONTROL for the instrument. A long
 *    press in a `BasicTextField` is a selection the platform definitely starts. If the fake
 *    toolbar records that, the fake is a valid observable and the first round's zero means the
 *    selection never happened (or never reached the toolbar) in the `SelectionContainer` case.
 *    If even this records nothing, the fake toolbar is simply not wired to this Compose version
 *    and every `toolbar.shown` assertion in `SelectionDismissTest` is unobservable — a harness
 *    defect, not an app defect.
 *  - [aLongPressSelectsInsideABareContainerWithoutTheToolbar] — TOOLBAR-INDEPENDENT check that the
 *    selection itself exists. After a long press the probe copies with Ctrl+C and reads the system
 *    clipboard. If text lands there, selection happened and only the toolbar observation is
 *    broken. If the clipboard stays empty, the long press does not select at all on this emulator,
 *    which points at the gesture or the platform rather than at the toolbar.
 */
class SelectionToolbarControlProbeTest {
    @get:Rule val compose = createComposeRule()

    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private val clipboard get() = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager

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

    private fun report(label: String, vararg pairs: Pair<String, Any?>) {
        val bundle = android.os.Bundle()
        bundle.putString("probe", label)
        for ((k, v) in pairs) bundle.putString(k, v?.toString() ?: "null")
        InstrumentationRegistry.getInstrumentation().sendStatus(2, bundle)
    }

    private fun clearClipboard() {
        InstrumentationRegistry.getInstrumentation().runOnMainSync {
            clipboard.setPrimaryClip(android.content.ClipData.newPlainText("", ""))
        }
    }

    private fun clipboardText(): String =
        clipboard.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty()

    @Test
    fun theRecordingToolbarSeesATextFieldSelection() {
        val initial = "Editable field text for the control probe."
        compose.setContent {
            var value by remember { mutableStateOf(initial) }
            CompositionLocalProvider(LocalTextToolbar provides toolbar) {
                Column {
                    BasicTextField(value = value, onValueChange = { value = it })
                }
            }
        }
        compose.waitForIdle()

        compose.onNodeWithText(initial).performTouchInput { longClick() }
        compose.waitForIdle()

        report("control-textfield", "toolbar_shown" to toolbar.shown, "show_menu_calls" to toolbar.shows)
        assertTrue(
            "PROBE control: a long press in a BasicTextField never reached the recording " +
                "LocalTextToolbar (showMenu calls=${toolbar.shows}). The fake toolbar is not a " +
                "valid observable on this Compose version, so the SelectionDismissTest " +
                "assertions on toolbar.shown are unobservable — a harness defect, not an app one.",
            toolbar.shown,
        )
    }

    @Test
    fun aLongPressSelectsInsideABareContainerWithoutTheToolbar() {
        clearClipboard()
        compose.setContent {
            // No toolbar override at all: the platform's own toolbar is in place, so the only thing
            // being measured is whether a long press produces a selection.
            SelectionContainer { BasicText(line) }
        }
        compose.waitForIdle()

        compose.onNodeWithText(line).performTouchInput { longClick() }
        compose.waitForIdle()

        // Copy whatever is selected. Compose maps Ctrl+C to "copy selection", so this reads the
        // selection state without asking the toolbar anything.
        compose.onNodeWithText(line).performKeyInput {
            keyDown(Key.CtrlLeft)
            keyDown(Key.C)
            keyUp(Key.C)
            keyUp(Key.CtrlLeft)
        }
        compose.waitForIdle()

        val copied = clipboardText()
        report("control-clipboard", "copied" to copied, "toolbar_shown" to toolbar.shown)
        assertTrue(
            "PROBE control: after a long press in a bare SelectionContainer and Ctrl+C the " +
                "clipboard is [$copied] — the long press did not select any text on this " +
                "emulator, so the selection gesture itself never happened.",
            copied.contains("Plain selectable"),
        )
    }
}
