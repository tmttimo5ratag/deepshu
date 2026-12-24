package com.labteto.dshmobile.ui.screens.main

import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.text.BasicText
import androidx.compose.material3.OutlinedTextField
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.Clipboard
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalTextToolbar
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.withKeyDown
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.input.key.Key
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/**
 * DIAGNOSTIC PROBE — credential clipboard policy, measured against the REAL platform paths.
 *
 * The app protects key fields with [com.labteto.dshmobile.ui.components.NoCopyTextToolbar]: it
 * wraps `LocalTextToolbar` and drops the copy/cut callbacks before delegating, so a user who
 * selects text in a key field must not be offered "Copy". A first round of probes showed that
 * Compose foundation 1.11.2 now shows the selection menu through
 * `AndroidTextContextMenuToolbarProvider`, which never calls `LocalTextToolbar.showMenu` — so the
 * wrapper may no longer be reachable at all.
 *
 * This file does not reason about that. It measures it, with one synthetic credential value that
 * is obviously fake ("SYNTHETIC-DUMMY-CREDENTIAL-0001"), and three separate tests:
 *
 *  - [plainFieldLeaksThroughTheKeyboardCopyControl] — POSITIVE CONTROL. The same synthetic value in
 *    a field with NO wrapper must reach the clipboard on Ctrl+C, otherwise the measurement method
 *    is broken and a negative result elsewhere would mean nothing.
 *  - [keyFieldMustNotLeakThroughTheKeyboardCopyControl] — the wrapped field. Same keys, same read.
 *  - [keyFieldMustNotOfferCopyInThePlatformContextMenu] — a real long press and a real click on the
 *    platform's own menu item, read back from the clipboard.
 *
 * No credential is hardcoded from the environment and none is invented as a result: the value is
 * the synthetic constant below, and every assertion prints what the clipboard actually held.
 */
class CredentialClipboardProbeTest {
    private companion object {
        /**
         * Obviously fake, but shaped like a key so a leak is unmistakable in clipboard evidence.
         * Deliberately not an "sk-" prefix: that prefix is what real provider keys use, and a probe
         * constant must never be mistakable for a live credential in a log or an evidence bundle.
         */
        const val SYNTHETIC_CREDENTIAL = "SYNTHETIC-DUMMY-CREDENTIAL-0001"
    }

    @get:Rule val compose = createComposeRule()

    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private val clipboard get() = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    private val secret = SYNTHETIC_CREDENTIAL

    private fun report(label: String, vararg pairs: Pair<String, Any?>) {
        val bundle = android.os.Bundle()
        bundle.putString("probe", label)
        for ((k, v) in pairs) bundle.putString(k, v?.toString() ?: "null")
        InstrumentationRegistry.getInstrumentation().sendStatus(2, bundle)
    }

    private fun seedClipboard(text: String) = InstrumentationRegistry.getInstrumentation().runOnMainSync {
        val cm = InstrumentationRegistry.getInstrumentation().targetContext
            .getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
        cm.setPrimaryClip(android.content.ClipData.newPlainText("probe", text))
    }

    private fun runBlockingCoroutine(block: suspend () -> Any?): Any? =
        kotlinx.coroutines.runBlocking { block() }

    private fun clearClipboard() = InstrumentationRegistry.getInstrumentation().runOnMainSync {
        clipboard.setPrimaryClip(android.content.ClipData.newPlainText("", ""))
    }

    private fun clipboardText(): String =
        clipboard.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty()

    private fun selectAllAndCopy(label: String) {
        compose.onNodeWithText(secret).requestFocus()
        compose.waitForIdle()
        compose.onNodeWithText(secret).performKeyInput {
            withKeyDown(Key.CtrlLeft) { pressKey(Key.A) }
        }
        compose.waitForIdle()
        compose.onNodeWithText(secret).performKeyInput {
            withKeyDown(Key.CtrlLeft) { pressKey(Key.C) }
        }
        compose.waitForIdle()
        report(label, "clipboard" to clipboardText())
    }

    @Test
    fun plainFieldLeaksThroughTheKeyboardCopyControl() {
        clearClipboard()
        compose.setContent {
            var value by remember { mutableStateOf(secret) }
            Column { OutlinedTextField(value = value, onValueChange = { value = it }) }
        }
        compose.waitForIdle()
        selectAllAndCopy("control-plain-field")
        assertTrue(
            "PROBE control: Ctrl+A/Ctrl+C in an UNWRAPPED text field left the clipboard as " +
                "[${clipboardText()}], so this measurement cannot detect a leak and the key-field " +
                "result below would prove nothing.",
            clipboardText().contains(secret),
        )
    }

    @Test
    fun keyFieldMustNotLeakThroughTheKeyboardCopyControl() {
        clearClipboard()
        compose.setContent {
            var value by remember { mutableStateOf(secret) }
            val delegate = LocalTextToolbar.current
            val safe = remember(delegate) {
                com.labteto.dshmobile.ui.components.NoCopyTextToolbar(delegate)
            }
            // The production shape: both the toolbar wrapper and the clipboard wrapper.
            val raw = LocalClipboard.current
            val safeClipboard = remember(raw) {
                com.labteto.dshmobile.ui.components.NoCopyClipboard(raw)
            }
            CompositionLocalProvider(
                LocalTextToolbar provides safe,
                LocalClipboard provides safeClipboard,
            ) {
                Column { OutlinedTextField(value = value, onValueChange = { value = it }) }
            }
        }
        compose.waitForIdle()
        selectAllAndCopy("key-field-keyboard")
        val got = clipboardText()
        assertTrue(
            "SECURITY: Ctrl+A/Ctrl+C in a key field protected by NoCopyTextToolbar + " +
                "NoCopyClipboard put [$got] on the system clipboard. If this fires, the setClipEntry " +
                "guard is bypassed and credentials can reach clipboard history and other apps.",
            !got.contains(secret),
        )
    }

    @Test
    fun keyFieldMustNotOfferCopyInThePlatformContextMenu() {
        clearClipboard()
        compose.setContent {
            val delegate = LocalTextToolbar.current
            val safe = remember(delegate) {
                com.labteto.dshmobile.ui.components.NoCopyTextToolbar(delegate)
            }
            CompositionLocalProvider(LocalTextToolbar provides safe) {
                Column { SelectionContainer { BasicText(secret) } }
            }
        }
        compose.waitForIdle()
        compose.onNodeWithText(secret).performTouchInput { longClick() }
        compose.waitForIdle()

        // The platform menu is a separate window. It is found through UiAutomation (a platform API,
        // so no new test dependency is introduced): every accessibility window is walked, and the
        // node whose text is one of the copy labels is clicked the way a user would click it.
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        instrumentation.waitForIdleSync()
        val automation = instrumentation.uiAutomation
        var clickedLabel: String? = null
        val labels = listOf("Copy", "Cut", "Salin", "Potong")
        for (window in automation.windows) {
            val root = window.root ?: continue
            val queue = ArrayDeque(listOf(root))
            var guard = 0
            while (queue.isNotEmpty() && guard++ < 400) {
                val node = queue.removeFirst()
                val text = node.text?.toString().orEmpty()
                if (labels.any { it.equals(text, ignoreCase = true) } && node.isClickable) {
                    node.performAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_CLICK)
                    clickedLabel = text
                    break
                }
                for (i in 0 until node.childCount) node.getChild(i)?.let { queue.addLast(it) }
            }
            if (clickedLabel != null) break
        }
        compose.waitForIdle()
        Thread.sleep(300)
        val got = clipboardText()
        report("key-field-menu", "clicked" to clickedLabel, "clipboard" to got)
        assertTrue(
            "PROBE SECURITY: the platform context menu offered a copy action on a key field " +
                "protected by NoCopyTextToolbar (clicked=[$clickedLabel], clipboard=[$got]). " +
                "Compose foundation 1.11.2 renders the selection menu through " +
                "AndroidTextContextMenuToolbarProvider, so LocalTextToolbar no longer governs it.",
            clickedLabel == null && !got.contains(secret),
        )
    }

    /**
     * The protection must hold in both states of the field. A key that is only hidden by dots can
     * be revealed, and revealing it must not turn the clipboard guard off — so the shown state is
     * measured with the same copy attempt as the hidden state.
     */
    @Test
    fun keyFieldMustNotLeakWhenTheCredentialIsShown() {
        clearClipboard()
        compose.setContent {
            var value by remember { mutableStateOf(secret) }
            val delegate = LocalTextToolbar.current
            val safe = remember(delegate) {
                com.labteto.dshmobile.ui.components.NoCopyTextToolbar(delegate)
            }
            val raw = LocalClipboard.current
            val safeClipboard = remember(raw) {
                com.labteto.dshmobile.ui.components.NoCopyClipboard(raw)
            }
            CompositionLocalProvider(
                LocalTextToolbar provides safe,
                LocalClipboard provides safeClipboard,
            ) {
                // Shown, not hidden: no VisualTransformation at all.
                Column { OutlinedTextField(value = value, onValueChange = { value = it }) }
            }
        }
        compose.waitForIdle()
        selectAllAndCopy("key-field-shown")
        val got = clipboardText()
        report("key-field-shown", "clipboard" to got)
        assertTrue(
            "SECURITY: a REVEALED key field let [$got] onto the clipboard even though the field is " +
                "guarded. Protection has to be consistent whether the credential is hidden or shown.",
            !got.contains(secret),
        )
    }

    /**
     * Paste is a read, and a secret field is allowed to accept one. Guarding writes must not make
     * the field unable to take text from the clipboard, otherwise the fix breaks a documented
     * product behaviour.
     */
    @Test
    fun aGuardedKeyFieldStillAcceptsPaste() {
        seedClipboard(secret)
        // Capture the real clipboard out of a composition, wrap it exactly as production does,
        // then exercise the two directions of the guard against the real system clipboard.
        var realClipboard: Clipboard? = null
        compose.setContent {
            realClipboard = LocalClipboard.current
            Column { OutlinedTextField(value = "", onValueChange = {}) }
        }
        compose.waitForIdle()
        val delegate = requireNotNull(realClipboard) { "no LocalClipboard in composition" }
        val guarded = com.labteto.dshmobile.ui.components.NoCopyClipboard(delegate)

        val read = runBlockingCoroutine { guarded.getClipEntry() }
        val readText = (read as? ClipEntry)?.clipData?.getItemAt(0)?.coerceToText(
            InstrumentationRegistry.getInstrumentation().targetContext,
        )?.toString()
        report("key-field-paste", "read" to readText)
        assertTrue(
            "SECURITY: a guarded key field can no longer READ the clipboard ([$readText]), so the " +
                "fix broke paste. Writes must be blocked, reads must not.",
            readText?.contains(secret) == true,
        )

        // And the write direction is dropped: a copy attempt leaves the clipboard untouched.
        clearClipboard()
        runBlockingCoroutine { guarded.setClipEntry(delegate.getClipEntry()) }
        report("key-field-write-blocked", "clipboard" to clipboardText())
        assertTrue(
            "SECURITY: NoCopyClipboard let a write through ([${clipboardText()}]).",
            !clipboardText().contains(secret),
        )
    }
}
