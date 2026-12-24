package com.labteto.dshmobile.ui.screens.main

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.contextmenu.provider.LocalTextContextMenuToolbarProvider
import androidx.compose.foundation.text.contextmenu.provider.TextContextMenuDataProvider
import androidx.compose.foundation.text.contextmenu.provider.TextContextMenuProvider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import com.labteto.dshmobile.R
import com.labteto.dshmobile.core.session.AssistantMessageNode
import com.labteto.dshmobile.core.session.ChatBlock
import com.labteto.dshmobile.core.session.ChatNode
import com.labteto.dshmobile.core.session.ConversationSnapshot
import com.labteto.dshmobile.ui.theme.DshTheme
import kotlinx.coroutines.suspendCancellableCoroutine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/**
 * A tap anywhere in the transcript ends a text selection made in it (issue #90).
 *
 * Every paragraph and every Thinking panel is its own SelectionContainer, and a container only
 * clears itself for a tap inside its own bounds. These pin the tap on a different paragraph, on the
 * inside of an expanded Thinking panel, and on a card's header, and the things that must not
 * change with it: the tap still reaches what it landed on, a draft keeps its focus when nothing is
 * selected, and the long press that starts a selection does not end it.
 *
 * ## Why the observable is a context menu provider, not a TextToolbar
 *
 * These tests used to watch `LocalTextToolbar`: a `RecordingToolbar : TextToolbar` recorded that
 * `showMenu` was called. On Compose foundation 1.11.2 that is no longer the path a selection takes.
 * A diagnostic run (51610531480) selected text in a bare `SelectionContainer` and its logcat shows
 * the menu appearing through
 * `AndroidTextContextMenuToolbarProvider.startActionMode` -> `TextToolbarHelperApi23.startActionMode`
 * -> `FloatingActionMode` -> `LocalFloatingToolbarPopup.show` (a `PopupDecorView` 461x168 px), while
 * `showMenu` was never called at all — all six "selection is live" assertions failed on a
 * mechanism that had stopped being the mechanism, not on a broken product.
 *
 * The replacement watches what the platform now actually invokes: `TextContextMenuProvider`.
 * `showTextContextMenu` is a suspending call that stays suspended while the menu is on screen, so
 * "entry = shown" and "cancellation = released" is the same lifecycle the old `shown`/`hide` pair
 * modelled, measured on the real path. Every assertion below is unchanged, so a real regression in
 * clearing a selection still fails these tests.
 */
class SelectionDismissTest {
    @get:Rule val compose = createComposeRule()

    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private fun string(id: Int) = context.getString(id)

    /**
     * Stands in for the platform's context menu and records its lifetime.
     *
     * `shown` becomes true when the platform asks for the menu to be displayed, and false when the
     * session is cancelled — which is what the selection machinery does the moment the selection is
     * cleared. A container that fails to clear leaves this suspended, and the assertion fails.
     */
    private class RecordingContextMenuProvider : TextContextMenuProvider {
        @Volatile var shown = false

        override suspend fun showTextContextMenu(textContextMenuDataProvider: TextContextMenuDataProvider) {
            shown = true
            try {
                suspendCancellableCoroutine<Unit> { }
            } finally {
                shown = false
            }
        }
    }

    private val provider = RecordingContextMenuProvider()


    private val first = "First paragraph of the reply, plain prose to select."
    private val second = "Second paragraph of the reply, also plain prose."
    private val thought = "Thinking it over before answering, in plain words."

    private fun assistant(seq: Long, vararg blocks: ChatBlock): ChatNode =
        AssistantMessageNode(seq = seq, messageId = "a$seq", turn = 1, step = 1, blocks = blocks.toList())

    private fun text(value: String) = ChatBlock("text", value)

    private fun reasoning(value: String) = ChatBlock("reasoning", value)

    @Composable
    private fun Transcript(nodes: List<ChatNode>, modifier: Modifier = Modifier) {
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
                modifier = modifier,
            )
        }
    }

    private fun transcript(nodes: List<ChatNode>) {
        compose.setContent {
            CompositionLocalProvider(LocalTextContextMenuToolbarProvider provides provider) { Transcript(nodes) }
        }
        compose.waitForIdle()
    }

    // The unmerged tree on purpose. A message is one clickable column (it toggles the action row), so
    // in the merged tree the node matching a paragraph is the whole column, and its centre can fall
    // on a Thinking header above the text rather than on the text.
    private fun textNode(textStart: String) =
        compose.onNodeWithText(textStart, substring = true, useUnmergedTree = true)

    private fun select(textStart: String) {
        textNode(textStart).performTouchInput { longClick() }
        compose.waitForIdle()
    }

    private fun tap(textStart: String) {
        textNode(textStart).performTouchInput { click(centerLeft.copy(x = 12f)) }
        compose.waitForIdle()
    }

    @Test
    fun aLongPressStartsASelectionAndItStaysUntilSomethingElseIsTapped() {
        transcript(listOf(assistant(2, text(first), text(second))))

        select("First paragraph")

        assertTrue("Holding a word should select it and show Copy / Select all", provider.shown)
    }

    @Test
    fun tappingAnotherParagraphClearsTheSelection() {
        transcript(listOf(assistant(2, text(first), text(second))))
        select("First paragraph")
        assertTrue(provider.shown)

        tap("Second paragraph")

        assertFalse("The highlight, handles and toolbar should be gone", provider.shown)
    }

    @Test
    fun tappingTheSameParagraphClearsTheSelection() {
        transcript(listOf(assistant(2, text(first), text(second))))
        select("First paragraph")
        assertTrue(provider.shown)

        tap("First paragraph")

        assertFalse(provider.shown)
    }

    @Test
    fun tappingInsideAnExpandedThinkingPanelClearsTheSelection() {
        transcript(listOf(assistant(2, reasoning(thought), text(first))))
        compose.onNodeWithText(string(R.string.chat_thought_process)).performClick()
        compose.waitForIdle()
        compose.onNodeWithText(thought, substring = true).assertExists()

        select("First paragraph")
        assertTrue(provider.shown)
        tap(thought)

        assertFalse("A tap inside an expanded card used to leave the selection up", provider.shown)
    }

    @Test
    fun selectingInsideAThinkingPanelAndTappingTheReplyClearsIt() {
        transcript(listOf(assistant(2, reasoning(thought), text(first))))
        compose.onNodeWithText(string(R.string.chat_thought_process)).performClick()
        compose.waitForIdle()

        select(thought)
        assertTrue(provider.shown)
        tap("First paragraph")

        assertFalse(provider.shown)
    }

    @Test
    fun theTapThatClearsASelectionStillReachesWhatItLandedOn() {
        transcript(listOf(assistant(2, reasoning(thought), text(first))))
        select("First paragraph")
        assertTrue(provider.shown)

        // The header is a button that opens the panel. It must still open on the tap that clears.
        compose.onNodeWithText(string(R.string.chat_thought_process)).performClick()
        compose.waitForIdle()

        assertFalse(provider.shown)
        compose.onNodeWithText(thought, substring = true).assertExists()
    }

    @Test
    fun aTapOnTheTranscriptLeavesADraftsFocusAloneWhenNothingIsSelected() {
        val draftFocus = FocusRequester()
        compose.setContent {
            CompositionLocalProvider(LocalTextContextMenuToolbarProvider provides provider) {
                Column(Modifier.fillMaxWidth()) {
                    var draft by remember { mutableStateOf("") }
                    BasicTextField(
                        value = draft,
                        onValueChange = { draft = it },
                        modifier = Modifier.fillMaxWidth().height(48.dp).focusRequester(draftFocus),
                    )
                    Transcript(listOf(assistant(2, text(first), text(second))), Modifier.height(400.dp))
                    LaunchedEffect(Unit) { draftFocus.requestFocus() }
                }
            }
        }
        compose.waitForIdle()
        compose.onNode(hasSetTextAction()).assertIsFocused()

        tap("Second paragraph")

        // No selection was live, so the keyboard stays with the draft.
        compose.onNode(hasSetTextAction()).assertIsFocused()
        assertEquals(false, provider.shown)
    }
}
