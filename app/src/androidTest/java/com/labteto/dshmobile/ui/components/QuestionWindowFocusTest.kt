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
import org.junit.Rule
import org.junit.Test

class QuestionWindowFocusTest {
    @get:Rule val compose = createComposeRule()
    private val questions = listOf(AskUserQuestionItem(id = "answer", question = "Which approach?"))

    @Test fun inlineFocusReleasesWhenItsWindowLosesFocusAndReturnsOnForeground() {
        var foreground by mutableStateOf(true)
        var visible by mutableStateOf(true)
        var paused by mutableStateOf(false)
        compose.setContent {
            val realWindow = LocalWindowInfo.current
            val window = remember { object : WindowInfo by realWindow {
                override val isWindowFocused: Boolean get() = foreground
            } }
            DshTheme {
                CompositionLocalProvider(LocalWindowInfo provides window) {
                    if (visible) Box(Modifier.height(700.dp)) {
                        QuestionsPanel("inline", questions, { null }, { null },
                            onFocusChange = { paused = it }, statusContent = { Text(if (paused) "Paused" else "Running") })
                    }
                }
            }
        }
        compose.onNode(hasSetTextAction()).performScrollTo().requestFocus()
        compose.waitUntil { paused }
        compose.runOnIdle { foreground = false }
        compose.waitUntil { !paused }
        compose.runOnIdle { foreground = true }
        compose.waitUntil { paused }
        compose.runOnIdle { visible = false }
        compose.waitUntil { !paused }
    }

    @Test fun expandedAnswerUsesDialogWindowInsteadOfUnfocusedParentWindow() {
        var paused by mutableStateOf(false)
        compose.setContent {
            val realWindow = LocalWindowInfo.current
            val unfocusedParent = remember { object : WindowInfo by realWindow {
                override val isWindowFocused: Boolean get() = false
            } }
            DshTheme {
                CompositionLocalProvider(LocalWindowInfo provides unfocusedParent) {
                    Box(Modifier.height(700.dp)) {
                        QuestionsPanel("sheet", questions, { null }, { null },
                            onFocusChange = { paused = it }, statusContent = { Text(if (paused) "Paused" else "Running") })
                    }
                }
            }
        }
        compose.onNode(hasSetTextAction()).performScrollTo().requestFocus()
        compose.runOnIdle { assertFalse("An unfocused input window cannot pause the timer", paused) }
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        compose.onNodeWithContentDescription(context.getString(R.string.ux_b_view_questions)).performClick()
        compose.onNode(hasSetTextAction()).performScrollTo().requestFocus()
        compose.waitUntil { paused }
        compose.onNodeWithContentDescription(context.getString(R.string.common_close)).performClick()
        // A bare waitUntil here is blind to this transition, and the reason is in the framework:
        // AndroidComposeUiTestImpl.waitUntil only calls MainTestClock.advanceTimeByFrame() and
        // Thread.sleep(10) per poll — it never calls waitForNextChoreographerFrame(). Closing the
        // sheet tears down a Dialog window, and that teardown is delivered on a real Choreographer
        // frame, so the poll kept reading paused=true for the whole budget (run 51638198501 arm 2:
        // threw at 1075 ms with pausedAfter=true) while waitForIdle observed paused=false in the
        // same gesture sequence (arm 1) and Compose reached idle (arm 3). waitForIdle inside the
        // poll makes the read observe that frame; the 1000 ms budget and the assertion are the
        // ones this test always had.
        compose.waitUntil(timeoutMillis = 1_000) {
            compose.waitForIdle()
            !paused
        }
    }
}
