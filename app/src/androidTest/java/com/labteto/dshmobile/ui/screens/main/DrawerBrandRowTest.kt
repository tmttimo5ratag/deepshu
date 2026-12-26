package com.labteto.dshmobile.ui.screens.main

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.labteto.dshmobile.connection.ConnectionPhase
import com.labteto.dshmobile.ui.theme.DshTheme
import com.labteto.dshmobile.ui.theme.ThemePreference
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/**
 * The drawer's top row keeps the Settings gear: on screen, a 48dp target, at the end of the row, at any
 * pane width and text size.
 *
 * The docked list of a landscape phone has about 225 to 270dp of content. The wordmark and a pill that
 * took its full width (up to 168dp) were laid out first and the gear got what was left, so at a larger
 * text size it sat past the pane's edge (the gear showed as a sliver at 200 percent). The wordmark now
 * gives way first when the pill would be squeezed below its readable minimum, while keeping "DSHU"
 * visible on realistic phone drawers (320dp–393dp) even with long host names or enlarged text.
 */
class DrawerBrandRowTest {

    @get:Rule val compose = createComposeRule()

    private fun show(
        widthDp: Int,
        fontScale: Float = 1f,
        host: String = "10.0.2.2",
        direction: LayoutDirection = LayoutDirection.Ltr,
        settings: Boolean = true,
        theme: ThemePreference? = null,
        phase: ConnectionPhase = ConnectionPhase.CONNECTED,
    ) {
        compose.setContent {
            val base = LocalDensity.current
            CompositionLocalProvider(
                LocalDensity provides Density(base.density, fontScale),
                LocalLayoutDirection provides direction,
            ) {
                val content: @androidx.compose.runtime.Composable () -> Unit = {
                    Box(Modifier.width(widthDp.dp).testTag("root")) {
                        DrawerBrandRow(
                            hostName = host,
                            phase = phase,
                            onPill = {},
                            onSettings = if (settings) ({}) else null,
                        )
                    }
                }
                if (theme != null) {
                    DshTheme(preference = theme, content = content)
                } else {
                    DshTheme(content = content)
                }
            }
        }
    }

    /** The gear is whole inside the pane and a 48dp target; the pill is inside it too. */
    private fun assertGearAndPillInside(widthDp: Int, scale: Float, host: String = "10.0.2.2") {
        val root = compose.onNodeWithTag("root").getUnclippedBoundsInRoot()
        val gear = compose.onNodeWithContentDescription("Settings").getUnclippedBoundsInRoot()
        assertTrue("the gear starts inside the pane at ${widthDp}dp x$scale (left ${gear.left})", gear.left >= root.left - 0.5.dp)
        assertTrue("the gear ends inside the pane at ${widthDp}dp x$scale (right ${gear.right} of ${root.right})", gear.right <= root.right + 0.5.dp)
        assertTrue("the gear is a 48dp target at ${widthDp}dp x$scale (${(gear.right - gear.left)} by ${(gear.bottom - gear.top)})", (gear.right - gear.left) >= 47.5.dp && (gear.bottom - gear.top) >= 47.5.dp)
        val pill = compose.onNodeWithText(host, useUnmergedTree = true).getUnclippedBoundsInRoot()
        assertTrue("the harness pill is inside the pane at ${widthDp}dp x$scale (right ${pill.right})", pill.right <= gear.left + 0.5.dp)
        assertTrue("the harness pill starts inside the pane at ${widthDp}dp x$scale", pill.left >= root.left - 0.5.dp)
    }

    /** The "DSHU" wordmark is displayed, unclipped inside the drawer row, and sits before the pill. */
    private fun assertWordmarkVisibleInside(widthDp: Int, scale: Float, host: String = "10.0.2.2") {
        assertGearAndPillInside(widthDp, scale, host)
        val root = compose.onNodeWithTag("root").getUnclippedBoundsInRoot()
        val pill = compose.onNodeWithText(host, useUnmergedTree = true).getUnclippedBoundsInRoot()
        val wordmarkNode = compose.onNodeWithText("DSHU").assertIsDisplayed()
        val wordmark = wordmarkNode.getUnclippedBoundsInRoot()
        assertTrue("DSHU starts inside the pane at ${widthDp}dp x$scale (left ${wordmark.left})", wordmark.left >= root.left - 0.5.dp)
        assertTrue("DSHU ends before the pill at ${widthDp}dp x$scale (right ${wordmark.right} vs pill ${pill.left})", wordmark.right <= pill.left + 0.5.dp)
    }

    @Test
    fun aPhoneDrawerKeepsTheWordmarkThePillAndTheGear() {
        show(widthDp = 340)
        assertWordmarkVisibleInside(340, 1f)
    }

    @Test
    fun a360dpPhoneDrawerWithLongHostKeepsDshuVisible() {
        // 360dp phone * 0.9 drawer fraction - 32dp horizontal padding = 292dp content width.
        val host = "deepseek-harness.example.internal"
        show(widthDp = 292, fontScale = 1f, host = host)
        assertWordmarkVisibleInside(292, 1f, host)
    }

    @Test
    fun a360dpPhoneDrawerAtLargeFontKeepsDshuVisible() {
        val host = "This phone"
        show(widthDp = 292, fontScale = 1.15f, host = host)
        assertWordmarkVisibleInside(292, 1.15f, host)
    }

    @Test
    fun a360dpPhoneDrawerAt130PercentKeepsDshuVisible() {
        val host = "192.168.1.100"
        show(widthDp = 292, fontScale = 1.3f, host = host)
        assertWordmarkVisibleInside(292, 1.3f, host)
    }

    @Test
    fun a360dpPhoneDrawerAt150PercentKeepsDshuVisible() {
        show(widthDp = 292, fontScale = 1.5f, host = "10.0.2.2")
        assertWordmarkVisibleInside(292, 1.5f, "10.0.2.2")
    }

    @Test
    fun a393dpPhoneDrawerWithLongHostAt115PercentKeepsDshuVisible() {
        // 393dp phone * 0.9 drawer fraction - 32dp horizontal padding ~= 322dp content width.
        val host = "deepseek-harness.example.internal"
        show(widthDp = 322, fontScale = 1.15f, host = host)
        assertWordmarkVisibleInside(322, 1.15f, host)
    }

    @Test
    fun a320dpNarrowPhoneDrawerKeepsDshuVisible() {
        // 320dp narrow phone * 0.9 drawer fraction - 32dp horizontal padding = 256dp content width.
        show(widthDp = 256, fontScale = 1f, host = "10.0.2.2")
        assertWordmarkVisibleInside(256, 1f, "10.0.2.2")
    }

    @Test
    fun a268dpDockedPaneWithLongHostAtNormalScaleKeepsDshuVisible() {
        val host = "deepseek-harness.example.internal"
        show(widthDp = 268, fontScale = 1f, host = host)
        assertWordmarkVisibleInside(268, 1f, host)
    }

    @Test
    fun a360dpPhoneDrawerKeepsDshuVisibleInDarkTheme() {
        val host = "deepseek-harness.example.internal"
        show(widthDp = 292, fontScale = 1f, host = host, theme = ThemePreference.DARK)
        assertWordmarkVisibleInside(292, 1f, host)
    }

    @Test
    fun a360dpPhoneDrawerKeepsDshuVisibleInLightTheme() {
        val host = "deepseek-harness.example.internal"
        show(widthDp = 292, fontScale = 1f, host = host, theme = ThemePreference.LIGHT)
        assertWordmarkVisibleInside(292, 1f, host)
    }

    @Test
    fun theDockedPaneKeepsTheGearAtThirteenHundredths() {
        show(widthDp = 268, fontScale = 1.3f)
        assertGearAndPillInside(268, 1.3f)
    }

    @Test
    fun theDockedPaneKeepsTheGearAtOneAndAHalf() {
        show(widthDp = 268, fontScale = 1.5f)
        assertGearAndPillInside(268, 1.5f)
    }

    @Test
    fun theDockedPaneKeepsTheGearAtDouble() {
        show(widthDp = 268, fontScale = 2f)
        assertGearAndPillInside(268, 2f)
        // The wordmark is what gave way for it.
        compose.onAllNodesWithText("DSHU").assertCountEquals(0)
    }

    @Test
    fun aSmallerPaneKeepsTheGearAtTheNormalTextSize() {
        show(widthDp = 225, fontScale = 1f)
        assertGearAndPillInside(225, 1f)
    }

    @Test
    fun aSmallerPaneKeepsTheGearAtThirteenHundredths() {
        show(widthDp = 225, fontScale = 1.3f)
        assertGearAndPillInside(225, 1.3f)
    }

    @Test
    fun theNarrowestPaneAtDoubleStillKeepsTheGear() {
        show(widthDp = 190, fontScale = 2f)
        val root = compose.onNodeWithTag("root").getUnclippedBoundsInRoot()
        val gear = compose.onNodeWithContentDescription("Settings").getUnclippedBoundsInRoot()
        assertTrue("the gear ends inside the pane (right ${gear.right} of ${root.right})", gear.right <= root.right + 0.5.dp)
        assertTrue("the gear is a 48dp target", (gear.right - gear.left) >= 47.5.dp && (gear.bottom - gear.top) >= 47.5.dp)
    }

    @Test
    fun aLongHostNameShortensItsLabelRatherThanPushOutTheGear() {
        show(widthDp = 225, fontScale = 1f, host = "deepseek-harness.example.internal")
        val root = compose.onNodeWithTag("root").getUnclippedBoundsInRoot()
        val gear = compose.onNodeWithContentDescription("Settings").getUnclippedBoundsInRoot()
        assertTrue("the gear ends inside the pane (right ${gear.right} of ${root.right})", gear.right <= root.right + 0.5.dp)
    }

    @Test
    fun inARightToLeftLanguageTheGearIsAtTheLeftEdge() {
        show(widthDp = 268, fontScale = 1.5f, direction = LayoutDirection.Rtl)
        val root = compose.onNodeWithTag("root").getUnclippedBoundsInRoot()
        val gear = compose.onNodeWithContentDescription("Settings").getUnclippedBoundsInRoot()
        assertTrue("the gear is at the left edge (left ${gear.left})", gear.left <= root.left + 0.5.dp)
        assertTrue("the gear is a 48dp target", (gear.right - gear.left) >= 47.5.dp)
    }

    @Test
    fun withNoSettingsThereIsNoGear() {
        show(widthDp = 268, settings = false)
        compose.onAllNodesWithContentDescription("Settings").assertCountEquals(0)
    }
}
