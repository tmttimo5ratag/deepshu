package com.labteto.dshmobile.ui.screens.main

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.longClick
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.test.platform.app.InstrumentationRegistry
import com.labteto.dshmobile.core.session.AssistantMessageNode
import com.labteto.dshmobile.core.session.ChatBlock
import com.labteto.dshmobile.core.session.ChatNode
import com.labteto.dshmobile.core.session.ConversationSnapshot
import com.labteto.dshmobile.core.session.ToolCallNode
import com.labteto.dshmobile.core.session.ToolResultNode
import com.labteto.dshmobile.core.session.UserMessageNode
import com.labteto.dshmobile.ui.theme.DshTheme
import kotlinx.serialization.json.Json
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/**
 * DIAGNOSTIC PROBE — why `HoldGestureTest#holdingAToolCallCopiesTheCommandItRan` cannot find its
 * node. The failing lookup is `onNodeWithText("List the sources")`, which asserts *exactly one* node
 * whose text equals that string.
 *
 * The product wraps a tool call's summary in `technicalDisplay()`, which is LRI + value + PDI
 * (`"\u2066…\u2069"`, `TechnicalText.kt:16`) so a right-to-left row cannot reorder a command. An
 * exact-match query can never see through those isolates, so the dependency is:
 *
 *  - if the row's semantics text contains the string but is not equal to it, the harness query is
 *    the defect and the product's behaviour is intact;
 *  - if no node's text contains the string at all, the summary is not rendered where the test
 *    believes it is, and the defect is in the layout or in the row model.
 *
 * This probe prints what is actually there, so the answer comes from the device, not from reading
 * code.
 */
class HoldSummaryTextProbeTest {
    @get:Rule val compose = createComposeRule()

    private val prompt = "Show me the sources."
    private val call = ToolCallNode(
        seq = 2,
        callId = "c1",
        name = "bash",
        arguments = """{"command":"ls -la src","description":"List the sources"}""",
        turn = 1,
        step = 1,
    )
    private val result = ToolResultNode(
        seq = 3,
        callId = "c1",
        content = Json.parseToJsonElement("""[{"type":"text","text":"main.kt"}]"""),
        isError = false,
        turn = 1,
        step = 1,
    )

    @Composable
    private fun Transcript(nodes: List<ChatNode>) {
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

    private fun report(label: String, body: String) {
        InstrumentationRegistry.getInstrumentation().sendStatus(
            2,
            android.os.Bundle().apply { putString("probe", label); putString("detail", body) },
        )
    }

    /** Every text this subtree renders, escaped, so invisible bidi marks show up as escapes. */
    private fun dumpTexts(child: Boolean): String {
        val matcher = if (child) {
            SemanticsMatcher.keyIsDefined(SemanticsProperties.Text)
        } else {
            hasText("", substring = true)
        }
        val nodes = compose.onAllNodes(matcher, useUnmergedTree = true).fetchSemanticsNodes()
        return nodes.joinToString(" | ") { node ->
            node.config.getOrNull(SemanticsProperties.Text)
                ?.joinToString("") { it.text }
                ?.escape()
                ?: "(none)"
        }
    }

    private fun String.escape(): String = buildString {
        for (ch in this@escape) {
            when (ch.code) {
                0x2066 -> append("<LRI>")
                0x2069 -> append("<PDI>")
                0x2067 -> append("<RLI>")
                0x2068 -> append("<FSI>")
                0x200E -> append("<LRM>")
                0x200F -> append("<RLM>")
                else -> append(ch)
            }
        }
    }

    @Test
    fun theCommandSummaryIsWrappedInBidiIsolates() {
        val nodes: List<ChatNode> = listOf(
            UserMessageNode(seq = 1, messageId = "u1", blocks = listOf(ChatBlock("text", prompt)), sourceKind = "user"),
            call,
            result,
        )
        compose.setContent { Transcript(nodes) }
        compose.waitForIdle()
        // Calls sit in a collapsed group; open it so the call's own row is composed.
        compose.onNodeWithText("Tool calls: 1").performClick()
        compose.waitForIdle()

        val exact = compose.onAllNodesWithText("List the sources").fetchSemanticsNodes().size
        val substring = compose.onAllNodesWithText("List the sources", substring = true)
            .fetchSemanticsNodes().size
        val all = dumpTexts(child = false)

        report(
            "hold-summary",
            "exact=$exact substring=$substring texts=[$all]",
        )
        assertTrue(
            "PROBE hold: the summary's semantics text is [$all] " +
                "(exact-match nodes=$exact, substring-match nodes=$substring). An exact-match query " +
                "cannot see through the bidi isolates the product adds on purpose, so " +
                "HoldGestureTest#holdingAToolCallCopiesTheCommandItRan has a harness query defect.",
            substring > 0,
        )
    }
}
