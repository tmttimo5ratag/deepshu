package com.labteto.dshmobile.ui.screens.main

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.dp
import com.labteto.dshmobile.core.session.ChatBlock
import com.labteto.dshmobile.core.session.ChatNode
import com.labteto.dshmobile.core.session.UserMessageNode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class SubagentTranscriptLazyListTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun nestedTranscriptScrollsAt100500And1000RowsWithoutComposingTheWholeList() {
        var nodes by mutableStateOf(transcript(100))
        lateinit var state: LazyListState

        compose.setContent {
            state = rememberLazyListState()
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
                BasicText("catalog")
                SubagentTranscriptList(
                    childId = "child",
                    nodes = nodes,
                    modifier = Modifier.height(320.dp),
                    listState = state,
                ) { node -> BasicText("event-${node.seq}") }
                BasicText("composer")
            }
        }

        for (count in listOf(100, 500, 1_000)) {
            compose.runOnIdle { nodes = transcript(count) }
            compose.waitForIdle()
            compose.runOnIdle {
                assertEquals(count, state.layoutInfo.totalItemsCount)
                assertTrue(state.layoutInfo.visibleItemsInfo.size < count)
            }
            compose.onNode(hasScrollToIndexAction()).performTouchInput { swipeUp() }
            compose.runOnIdle { assertTrue(state.firstVisibleItemIndex > 0) }
            compose.onNode(hasScrollToIndexAction()).performScrollToIndex(count - 1)
            compose.onNodeWithText("event-${count - 1}").assertIsDisplayed()
        }
    }

    private fun transcript(count: Int): List<ChatNode> = (0 until count).map { index ->
        UserMessageNode(
            seq = index.toLong(),
            messageId = "message-$index",
            blocks = listOf(ChatBlock(kind = "text", text = "event-$index")),
            sourceKind = "user",
        )
    }
}
