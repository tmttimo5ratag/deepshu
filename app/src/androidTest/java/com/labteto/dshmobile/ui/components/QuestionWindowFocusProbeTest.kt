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
 * its final `compose.waitUntil { !paused }` (line 84) after the sheet's close button is clicked,
 * with only "condition still not satisfied after 1000 ms".
 *
 * Round 1 (run 51632111516) measured the platform and contradicted three hypotheses at once:
 * the sheet really closed (`viewQuestions` 1 -> 0 -> 1, `closeButtons` 1 -> 0), `onDismiss` never
 * ran (`dismissed=0`), and `paused` already read `false` right after `waitForIdle()`. That leaves
 * ONE variable between round 1 and the real test: the wait mechanism itself. Round 1 read the
 * state after `waitForIdle()`; the acceptance test asks `waitUntil { !paused }`.
 *
 * So this round holds the gesture sequence fixed and varies only the wait, while counting how
 * often `onFocusChange` fires — a report that keeps firing would mean Compose never reaches idle,
 * which would make `waitUntil` time out even though the state is already correct.
 *
 * Every arm reports by failing with its measurements, so the numbers land in the XML.
 */
class QuestionWindowFocusProbeTest {
    @get:Rule val compose = createComposeRule()
    private val questions = listOf(AskUserQuestionItem(id = "answer", question = "Which approach?"))

    /** The acceptance sequence, with the wait left to each arm. */
    private inner class Harness {
        var paused by mutableStateOf(false)
        var dismissed = 0
        var reports = 0
        val log = StringBuilder()

        fun setUp() {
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
                                onFocusChange = { reports += 1; paused = it },
                                statusContent = { Text(if (paused) "Paused" else "Running") })
                        }
                    }
                }
            }
        }

        lateinit var openSheet: String
        lateinit var close: String

        fun labels() {
            val ctx = InstrumentationRegistry.getInstrumentation().targetContext
            openSheet = ctx.getString(R.string.ux_b_view_questions)
            close = ctx.getString(R.string.common_close)
        }

        fun step(name: String) {
            val sheets = compose.onAllNodesWithContentDescription(openSheet)
                .fetchSemanticsNodes().size
            val closes = compose.onAllNodesWithContentDescription(close)
                .fetchSemanticsNodes().size
            log.append("$name paused=$paused reports=$reports dismissed=$dismissed ")
            log.append("viewQuestions=$sheets closeButtons=$closes\n")
        }

        /** Everything up to and including the close click — identical to the failing test. */
        fun upToCloseClick() {
            step("initial")
            compose.onNode(hasSetTextAction()).performScrollTo().requestFocus()
            compose.waitForIdle()
            step("afterFocusInline")

            compose.onNodeWithContentDescription(openSheet).performClick()
            compose.waitForIdle()
            step("afterOpenSheet")

            compose.onNode(hasSetTextAction()).performScrollTo().requestFocus()
            compose.waitForIdle()
            step("afterFocusSheet")

            compose.onNodeWithContentDescription(close).performClick()
        }
    }

    /** ARM 1 — round 1 reproduced: sync, then read. Control for "does the platform release". */
    @Test
    fun arm1_readAfterWaitForIdle() {
        val h = Harness()
        h.setUp()
        h.labels()
        h.upToCloseClick()
        compose.waitForIdle()
        h.step("afterCloseClick")
        fail("PROBE QWF ARM1 (waitForIdle then read): " + h.log.toString())
    }

    /** ARM 2 — swap only the wait for the real test's `waitUntil`. Does it throw, and when? */
    @Test
    fun arm2_waitUntilReportsWhetherItThrows() {
        val h = Harness()
        h.setUp()
        h.labels()
        h.upToCloseClick()
        val started = System.currentTimeMillis()
        var thrown: String? = null
        try {
            compose.waitUntil(timeoutMillis = 1_000) { !h.paused }
        } catch (t: Throwable) {
            thrown = "${t.javaClass.simpleName}: ${t.message}"
        }
        h.log.append("arm2 threw=${thrown != null} afterMs=")
        h.log.append("${System.currentTimeMillis() - started} pausedAfter=${h.paused}\n")
        h.step("afterWaitUntil")
        fail("PROBE QWF ARM2 (waitUntil): thrown=$thrown\n" + h.log.toString())
    }

    /** ARM 3 — the exact acceptance sequence, plus a report count over a quiet window. */
    @Test
    fun arm3_exactSequenceWithReportCount() {
        val h = Harness()
        h.setUp()
        h.labels()
        h.upToCloseClick()
        compose.waitForIdle()
        h.step("afterCloseClick")
        val before = h.reports
        Thread.sleep(500)
        compose.waitForIdle()
        h.step("after500msSleep")
        h.log.append("reportsDuring500ms=${h.reports - before} ")
        h.log.append("(a steady stream means Compose never idles)\n")
        fail("PROBE QWF ARM3 (report count): " + h.log.toString())
    }
}
