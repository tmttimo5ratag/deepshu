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
import androidx.compose.ui.test.ComposeTimeoutException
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
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/**
 * DIAGNOSTIC PROBE — not an acceptance test. Never port to the acceptance branch.
 *
 * Negative control for the QWF-01 wait fix. The acceptance test now polls with
 * `waitUntil(1_000) { waitForIdle(); !paused }`, because run 51638198501 showed the bare poll
 * never observed the release (arm 2: threw at 1075 ms with pausedAfter=true) while waitForIdle
 * did (arm 1: paused=false, reports=8).
 *
 * A wait that observes the release is only worth something if it still fails when the release
 * never happens. So this class runs the same gesture sequence twice: once WITHOUT the close click
 * (the release must not be observed and the wait must time out inside its 1000 ms budget) and
 * once WITH it (the release must be observed). If the negative arm ever passes, the assertion in
 * the acceptance test is vacuous and the fix has to be re-derived.
 */
class QuestionWindowFocusNegativeControlTest {
    @get:Rule val compose = createComposeRule()
    private val questions = listOf(AskUserQuestionItem(id = "answer", question = "Which approach?"))

    private inner class Harness {
        var paused by mutableStateOf(false)
        var dismissed = 0
        var reports = 0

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

        /** Everything up to the close click, which the caller decides whether to perform. */
        fun upToCloseClick() {
            compose.onNode(hasSetTextAction()).performScrollTo().requestFocus()
            compose.waitForIdle()
            compose.onNodeWithContentDescription(openSheet).performClick()
            compose.waitForIdle()
            compose.onNode(hasSetTextAction()).performScrollTo().requestFocus()
            compose.waitForIdle()
        }

        fun clickClose() {
            compose.onNodeWithContentDescription(close).performClick()
        }
    }

    /** The wait the acceptance test now uses. */
    private fun Harness.awaitRelease() {
        compose.waitUntil(timeoutMillis = 1_000) {
            compose.waitForIdle()
            !paused
        }
    }

    /** Without the close click the sheet stays open, so the pause must never be released. */
    @Test
    fun negativeControl_releaseWaitTimesOutWithoutTheCloseClick() {
        val h = Harness()
        h.setUp()
        h.labels()
        h.upToCloseClick()
        assertTrue("the focused dialog field must pause the timer", h.paused)

        val started = System.currentTimeMillis()
        var timedOut = false
        try {
            h.awaitRelease()
        } catch (t: ComposeTimeoutException) {
            timedOut = true
        }
        val elapsed = System.currentTimeMillis() - started

        assertTrue(
            "negative control lost its teeth: the release wait returned while the sheet was " +
                "still open (paused=${h.paused} reports=${h.reports} elapsed=${elapsed}ms)",
            timedOut,
        )
        assertTrue(
            "the wait must respect its 1000 ms budget, took ${elapsed}ms",
            elapsed < 3_000,
        )
        assertTrue(
            "paused must still be true when the sheet was never closed",
            h.paused,
        )
    }

    /** With the close click the same wait must observe the release, and paused must be false. */
    @Test
    fun positiveControl_releaseWaitObservesTheClose() {
        val h = Harness()
        h.setUp()
        h.labels()
        h.upToCloseClick()
        h.clickClose()

        h.awaitRelease()

        compose.runOnIdle {
            assertFalse(
                "closing the sheet must release the timer pause (reports=${h.reports})",
                h.paused,
            )
        }
    }
}
