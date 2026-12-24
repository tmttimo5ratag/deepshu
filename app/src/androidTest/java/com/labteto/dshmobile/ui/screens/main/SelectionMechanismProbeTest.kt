package com.labteto.dshmobile.ui.screens.main

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalTextToolbar
import androidx.compose.ui.platform.TextToolbar
import androidx.compose.ui.platform.TextToolbarStatus
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import com.labteto.dshmobile.core.session.AssistantMessageNode
import com.labteto.dshmobile.core.session.ChatBlock
import com.labteto.dshmobile.core.session.ChatNode
import com.labteto.dshmobile.core.session.ConversationSnapshot
import com.labteto.dshmobile.ui.components.clearSelectionOnTap
import com.labteto.dshmobile.ui.theme.DshTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/**
 * DIAGNOSTIC PROBE — measures the platform, asserts nothing about the app's behaviour.
 *
 * Six `SelectionDismissTest` failures all stop at `assertTrue(toolbar.shown)`, i.e. the first
 * observation after a long press. That single line can be wrong in three different worlds, and
 * this file tells them apart instead of guessing:
 *
 *  - [aBareSelectionContainerLongPressReachesTheTextToolbar] — plainest possible case: a bare
 *    `BasicText` in a `SelectionContainer`, `LocalTextToolbar` replaced by a recording fake. If
 *    this fails, the fake toolbar is not a valid observable on this Compose version and the six
 *    failures are a test-harness defect.
 *  - [aSelectionInsideTheTranscriptsListWrapperStillReachesTheToolbar] — same bare text, but
 *    inside the real layout the transcript uses: a `LazyColumn` with `reverseLayout = true` and
 *    bottom alignment, wrapped in `clearSelectionOnTap()`. If this fails while the first passes,
 *    the gesture plumbing in the transcript layout is what eats the long press.
 *  - [theRealTranscriptStartsASelection] — the actual `ChatTranscript` with the same fake toolbar,
 *    reproducing the failing assertion as closely as possible. If the first two pass and this
 *    fails, the cause is inside the message rendering, not the toolbar and not the list wrapper.
 *
 * Nothing here weakens an existing assertion, and nothing is @Ignore'd: each probe reports its own
 * measurement through `sendStatus` so the logcat carries the numbers even when it fails.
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

    private fun report(name: String) {
        InstrumentationRegistry.getInstrumentation().sendStatus(
            2,
            android.os.Bundle().apply {
                putString("probe", name)
                putBoolean("toolbar_shown", toolbar.shown)
                putInt("show_menu_calls", toolbar.shows)
            },
        )
    }

    private fun longPress(value: String) {
        compose.onNodeWithText(value).performTouchInput { longClick() }
        compose.waitForIdle()
    }

    @Test
    fun aBareSelectionContainerLongPressReachesTheTextToolbar() {
        compose.setContent {
            CompositionLocalProvider(LocalTextToolbar provides toolbar) {
                Column { SelectionContainer { BasicText(line) } }
            }
        }
        compose.waitForIdle()
        longPress(line)
        report("bare-selection-container")
        assertTrue(
            "PROBE bare: a long press in a bare SelectionContainer never reached " +
                "LocalTextToolbar (showMenu calls=${toolbar.shows}). The fake toolbar is not an " +
                "observable here, so the six SelectionDismissTest failures are a harness defect.",
            toolbar.shown,
        )
    }

    @Test
    fun aSelectionInsideTheTranscriptsListWrapperStillReachesTheToolbar() {
        compose.setContent {
            CompositionLocalProvider(LocalTextToolbar provides toolbar) {
                Box(Modifier.fillMaxSize().clearSelectionOnTap()) {
                    LazyColumn(state = rememberLazyListState(), reverseLayout = true) {
                        item { SelectionContainer(Modifier.height(60.dp)) { BasicText(line) } }
                    }
                }
            }
        }
        compose.waitForIdle()
        longPress(line)
        report("lazycolumn-clearSelectionOnTap")
        assertTrue(
            "PROBE wrapper: a long press inside the transcript's LazyColumn + clearSelectionOnTap " +
                "framing never reached LocalTextToolbar (showMenu calls=${toolbar.shows}). The " +
                "gesture plumbing eats the long press before selection can start.",
            toolbar.shown,
        )
    }

    @Test
    fun theRealTranscriptStartsASelection() {
        val text = "First paragraph of the reply, plain prose to select."
        val nodes: List<ChatNode> = listOf(
            AssistantMessageNode(
                seq = 2,
                messageId = "a2",
                turn = 1,
                step = 1,
                blocks = listOf(ChatBlock("text", text)),
            ),
        )
        compose.setContent {
            CompositionLocalProvider(LocalTextToolbar provides toolbar) {
                DshTheme {
                    ChatTranscript(
                        conversation = ConversationSnapshot(sessionId = "s1", nodes = nodes),
                        loading = false,
                        loadingOlder = false,
                        loadOlderFailed = false,
                        context = ChatNodeContext(
                            nodes = nodes,
                            running = false,
                            cwd = "/home/me/project",
                            onOpenSubagent = {},
                            onBranchFrom = {},
                            onFeedback = { _, _ -> },
                        ),
                        listState = rememberLazyListState(),
                        onLoadOlder = {},
                    )
                }
            }
        }
        compose.waitForIdle()
        compose.onNodeWithText("First paragraph", substring = true, useUnmergedTree = true)
            .performTouchInput { longClick() }
        compose.waitForIdle()
        report("real-chat-transcript")
        assertTrue(
            "PROBE transcript: the real ChatTranscript did not start a selection on long press " +
                "(showMenu calls=${toolbar.shows}). The cause is inside message rendering.",
            toolbar.shown,
        )
    }
}
