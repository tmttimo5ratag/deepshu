package com.labteto.dshmobile.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.WindowInfo
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNode
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import com.labteto.dshmobile.R
import com.labteto.dshmobile.core.wire.dto.AskUserQuestionItem
import com.labteto.dshmobile.ui.theme.DshTheme
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test

/**
 * DIAGNOSTIC PROBE — not an acceptance test. Never port to the acceptance branch.
 *
 * `QuestionWindowFocusTest#expandedAnswerUsesDialogWindowInsteadOfUnfocusedParentWindow` fails at
 * its final `compose.waitUntil { !paused }` after the sheet's close button is clicked. The failure
 * says only "condition still not satisfied after 1000 ms", which is compatible with at least three
 * different causes: the sheet never closed, it closed but the card never disposed, or it disposed
 * but the release took longer than the wait. Raising the timeout would answer none of them, so this
 * measures instead:
 *
 *  - did the click reach the sheet's own close affordance (sheet still present?),
 *  - did the panel's `onDismiss` run at all,
 *  - what is `paused` at each step, and how long after the click does it release.
 *
 * It reports by failing with the measurements, so the numbers land in the instrumentation XML.
 */
class QuestionWindowFocusProbeTest {
    @get:Rule val compose = createComposeRule()
    private val questions = listOf(AskUserQuestionItem(id = "answer", question = "Which approach?"))

    @Test
    fun measureWhatHappensAfterTheSheetCloseIsClicked() {
        var paused by mutableStateOf(false)
        var dismissed = 0
        compose.setContent {
            val realWindow = LocalWindowInfo.current
            val unfocusedParent = remember {
                object : WindowInfo by realWindow {
                    override val isWindowFocused: Boolean get() = false
                }
            }
            DshTheme {
                CompositionLocalProvider(LocalWindowInfo provides unfocusedParent) {
                    Box(Modifier.height(700.dp)) {
                        QuestionsPanel("sheet", questions, { null }, { dismissed += 1; null },
                            onFocusChange = { paused = it },
                            statusContent = { Text(if (paused) "Paused" else "Running") })
                    }
                }
            }
        }
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val viewQuestions = context.getString(R.string.ux_b_view_questions)
        val close = context.getString(R.string.common_close)

        val log = StringBuilder()
        fun step(name: String) {
            val sheets = compose.onAllNodesWithContentDescription(viewQuestions).fetchSemanticsNodes().size
            val closes = compose.onAllNodesWithContentDescription(close).fetchSemanticsNodes().size
            val fields = compose.onAllNodes(hasSetTextAction()).fetchSemanticsNodes().size
            log.append("$name paused=$paused dismissed=$dismissed viewQuestions=$sheets ")
            log.append("closeButtons=$closes fields=$fields\n")
        }

        step("initial")
        compose.onNode(hasSetTextAction()).performScrollTo().requestFocus()
        compose.waitForIdle()
        step("afterFocusInline")

        compose.onNodeWithContentDescription(viewQuestions).performClick()
        compose.waitForIdle()
        step("afterOpenSheet")

        compose.onNode(hasSetTextAction()).performScrollTo().requestFocus()
        compose.waitForIdle()
        step("afterFocusSheet")

        compose.onNodeWithContentDescription(close).performClick()
        compose.waitForIdle()
        step("afterCloseClick")

        // Poll without changing the 1000 ms budget: how long does the release actually take?
        val start = System.currentTimeMillis()
        var releasedAt = -1L
        var i = 0
        while (i < 60 && releasedAt < 0) {
            compose.waitForIdle()
            if (!paused) releasedAt = System.currentTimeMillis() - start else Thread.sleep(50)
            i++
        }
        log.append("releasedAfterMs=$releasedAt (started polling after the 1000 ms wait the test uses)\n")
        step("afterPoll")

        fail("PROBE QWF: " + log.toString())
    }
}
