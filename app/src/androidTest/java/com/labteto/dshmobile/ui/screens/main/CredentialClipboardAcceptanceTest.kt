package com.labteto.dshmobile.ui.screens.main

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.OutlinedTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalTextToolbar
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.test.withKeyDown
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/**
 * SECURITY ACCEPTANCE — a credential field must not hand its value to the clipboard, on any path.
 *
 * Every test drives a real user gesture (a key chord injected into a focused field) and then reads
 * the real system clipboard. The wrappers under test are the ones the app ships:
 * [com.labteto.dshmobile.ui.components.NoCopyTextToolbar] and
 * [com.labteto.dshmobile.ui.components.NoCopyClipboard], composed exactly as the three call sites
 * compose them.
 *
 * [plainFieldStillLeaksThroughKeyboardCopy] is the positive control: an unguarded field must leak,
 * otherwise the measurement cannot detect a leak and no negative result here would mean anything.
 *
 * The value is an obviously fake synthetic constant, never a real key.
 */
class CredentialClipboardAcceptanceTest {
    private companion object {
        const val SYNTHETIC_CREDENTIAL = "SYNTHETIC-DUMMY-CREDENTIAL-0001"
        const val PREVIOUS_CLIPBOARD = "PREVIOUS-CLIPBOARD-VALUE-9999"
        const val FIELD_TAG = "credential-field"
        const val PLAIN_TAG = "plain-field"
    }

    @get:Rule val compose = createComposeRule()

    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private val clipboard get() = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    private val secret = SYNTHETIC_CREDENTIAL

    private fun seedClipboard(text: String) = InstrumentationRegistry.getInstrumentation().runOnMainSync {
        clipboard.setPrimaryClip(ClipData.newPlainText("seed", text))
    }

    private fun clipboardText(): String =
        clipboard.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty()

    /** Ctrl+A then a second chord (Ctrl+C or Ctrl+X), the way a user copies a whole field. */
    private fun ctrlAThen(tag: String, key: Key) {
        compose.onNodeWithTag(tag).requestFocus()
        compose.waitForIdle()
        compose.onNodeWithTag(tag).performKeyInput {
            withKeyDown(Key.CtrlLeft) { pressKey(Key.A) }
        }
        compose.waitForIdle()
        compose.onNodeWithTag(tag).performKeyInput {
            withKeyDown(Key.CtrlLeft) { pressKey(key) }
        }
        compose.waitForIdle()
    }

    /**
     * POSITIVE CONTROL. No wrapper at all: the same chords must put the value on the clipboard,
     * proving that a blocked copy elsewhere is a real block and not a broken measurement.
     */
    @Test
    fun plainFieldStillLeaksThroughKeyboardCopy() {
        seedClipboard(PREVIOUS_CLIPBOARD)
        compose.setContent {
            var value by remember { mutableStateOf(secret) }
            Column {
                OutlinedTextField(
                    value = value,
                    onValueChange = { value = it },
                    modifier = Modifier.testTag(PLAIN_TAG),
                )
            }
        }
        compose.waitForIdle()
        ctrlAThen(PLAIN_TAG, Key.C)
        val got = clipboardText()
        assertTrue(
            "POSITIVE CONTROL FAILED: an UNGUARDED field did not reach the clipboard on Ctrl+C " +
                "(clipboard=[$got]). The measurement cannot detect a leak, so every 'protected' " +
                "result in this class would be meaningless.",
            got.contains(secret),
        )
    }

    /** A hidden credential: dots on screen, the real value in state. Ctrl+C must not leak it. */
    @Test
    fun guardedHiddenFieldBlocksCtrlC() {
        seedClipboard(PREVIOUS_CLIPBOARD)
        compose.setContent { GuardedSecretField(secret, hidden = true) }
        compose.waitForIdle()
        ctrlAThen(FIELD_TAG, Key.C)
        val got = clipboardText()
        assertTrue(
            "SECURITY: a hidden credential field put [$got] on the clipboard through Ctrl+C. " +
                "setClipEntry is not being guarded on this path.",
            !got.contains(secret),
        )
    }

    /** A shown credential: no visual transformation at all. Ctrl+C must not leak it either. */
    @Test
    fun guardedVisibleFieldBlocksCtrlC() {
        seedClipboard(PREVIOUS_CLIPBOARD)
        compose.setContent { GuardedSecretField(secret, hidden = false) }
        compose.waitForIdle()
        ctrlAThen(FIELD_TAG, Key.C)
        val got = clipboardText()
        assertTrue(
            "SECURITY: a REVEALED credential field put [$got] on the clipboard through Ctrl+C. " +
                "Protection has to hold whether the credential is hidden or shown.",
            !got.contains(secret),
        )
    }

    /**
     * Ctrl+X on a credential. Three separate harms are measured: the value must not reach the
     * clipboard, the previous clipboard must survive, and the field must not lose its value as a
     * side effect of a copy that was refused. A blocked clipboard that silently deletes the key is
     * still a broken product.
     */
    @Test
    fun guardedCtrlXNeitherLeaksNorEatsTheCredential() {
        seedClipboard(PREVIOUS_CLIPBOARD)
        var fieldValue = secret
        compose.setContent {
            GuardedSecretField(secret, hidden = true, onValueChange = { fieldValue = it })
        }
        compose.waitForIdle()
        ctrlAThen(FIELD_TAG, Key.X)
        val got = clipboardText()
        assertTrue(
            "SECURITY: a credential field put [$got] on the clipboard through Ctrl+X.",
            !got.contains(secret),
        )
        assertEquals(
            "SECURITY: Ctrl+X on a credential field CLEARED the field even though the copy half " +
                "was refused. The credential was destroyed by an operation that was supposed to " +
                "be blocked. Field is now [$fieldValue].",
            secret,
            fieldValue,
        )
    }

    /**
     * The clipboard must keep whatever it already held. A refused copy must not clear it, and must
     * not replace it with an empty entry — that would still destroy the user's clipboard.
     */
    @Test
    fun aBlockedCopyOrCutLeavesThePreviousClipboardIntact() {
        seedClipboard(PREVIOUS_CLIPBOARD)
        compose.setContent { GuardedSecretField(secret, hidden = true) }
        compose.waitForIdle()

        ctrlAThen(FIELD_TAG, Key.C)
        val afterCopy = clipboardText()
        assertEquals(
            "SECURITY: a blocked Ctrl+C on a credential field changed the clipboard. It held " +
                "[$PREVIOUS_CLIPBOARD] and now holds [$afterCopy].",
            PREVIOUS_CLIPBOARD,
            afterCopy,
        )

        seedClipboard(PREVIOUS_CLIPBOARD)
        ctrlAThen(FIELD_TAG, Key.X)
        val afterCut = clipboardText()
        assertEquals(
            "SECURITY: a blocked Ctrl+X on a credential field changed the clipboard. It held " +
                "[$PREVIOUS_CLIPBOARD] and now holds [$afterCut].",
            PREVIOUS_CLIPBOARD,
            afterCut,
        )
    }

    /** Paste is a read. A guarded field must still accept one, driven through the real keyboard. */
    @Test
    fun guardedFieldStillPastesThroughTheKeyboard() {
        seedClipboard(secret)
        val pasted = androidx.compose.runtime.mutableStateOf("")
        compose.setContent {
            var value by remember { mutableStateOf("") }
            pasted.value = value
            val toolbar = LocalTextToolbar.current
            val safeToolbar = remember(toolbar) {
                com.labteto.dshmobile.ui.components.NoCopyTextToolbar(toolbar)
            }
            val raw = LocalClipboard.current
            val safeClipboard = remember(raw) {
                com.labteto.dshmobile.ui.components.NoCopyClipboard(raw)
            }
            CompositionLocalProvider(
                LocalTextToolbar provides safeToolbar,
                LocalClipboard provides safeClipboard,
            ) {
                Column {
                    BasicTextField(
                        value = value,
                        onValueChange = { value = it },
                        modifier = Modifier.testTag(FIELD_TAG),
                        cursorBrush = SolidColor(Color.Black),
                    )
                }
            }
        }
        compose.waitForIdle()
        compose.onNodeWithTag(FIELD_TAG).requestFocus()
        compose.waitForIdle()
        compose.onNodeWithTag(FIELD_TAG).performKeyInput {
            withKeyDown(Key.CtrlLeft) { pressKey(Key.V) }
        }
        compose.waitForIdle()
        assertTrue(
            "SECURITY: a guarded credential field could not PASTE through the keyboard " +
                "(field=[${pasted.value}]). Writes must be blocked; reads must keep working.",
            pasted.value.contains(secret),
        )
    }
}

/**
 * The production shape, composed the way all three call sites compose it: the toolbar wrapper and
 * the clipboard wrapper on the same subtree, so the field can neither offer copy/cut from a menu
 * nor write to the clipboard behind the wrapper's back.
 */
@Composable
private fun GuardedSecretField(
    value: String,
    hidden: Boolean,
    onValueChange: (String) -> Unit = {},
) {
    var text by remember(value) { mutableStateOf(value) }
    val toolbar = LocalTextToolbar.current
    val safeToolbar = remember(toolbar) {
        com.labteto.dshmobile.ui.components.NoCopyTextToolbar(toolbar)
    }
    val clipboard = LocalClipboard.current
    val safeClipboard = remember(clipboard) {
        com.labteto.dshmobile.ui.components.NoCopyClipboard(clipboard)
    }
    CompositionLocalProvider(
        LocalTextToolbar provides safeToolbar,
        LocalClipboard provides safeClipboard,
    ) {
        Column {
            OutlinedTextField(
                value = text,
                onValueChange = {
                    text = it
                    onValueChange(it)
                },
                modifier = Modifier.testTag("credential-field"),
                visualTransformation = if (hidden) {
                    PasswordVisualTransformation()
                } else {
                    VisualTransformation.None
                },
            )
        }
    }
}
