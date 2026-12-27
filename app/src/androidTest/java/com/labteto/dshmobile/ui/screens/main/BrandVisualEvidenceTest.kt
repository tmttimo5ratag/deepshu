package com.labteto.dshmobile.ui.screens.main

import android.graphics.Bitmap
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import com.labteto.dshmobile.connection.ConnectionPhase
import com.labteto.dshmobile.ui.components.MascotMark
import com.labteto.dshmobile.ui.components.MascotState
import com.labteto.dshmobile.ui.theme.DshTheme
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import java.io.File

/**
 * C08 — F05-R.1 visual-evidence capture with a target-content check for the drawer.
 *
 * Corrects the R2 assumption that OS launcher screenshots are categorically
 * impossible: `UiAutomation.takeScreenshot()` captures the **whole device
 * display**, not only the app window, so an OS surface (the launcher home
 * screen) *can* be captured when the privacy gate is permitted.
 *
 * Evidence is written to `files/sheets/`, which the instrumentation workflow
 * already pulls to the host (the active `run-as cat files/sheets` loop in
 * `.github/scripts/android-instrumented-tests.sh`). No workflow or
 * `build.gradle.kts` change is required — the existing pull picks up any new
 * PNG in `files/sheets`. The drawer capture asserts its DSHU label and varied target pixels;
 * the launcher and mascot captures remain best-effort. The existing
 * 274-test contract is untouched (these are additional, separately-tracked
 * visual tests).
 *
 * Surface classification (see 06_C08_CAPTURE_VALIDATION.md):
 *  - `04-drawer-dshu`       — **component-level** (isolated composable):
 *    `DrawerBrandRow` (mascot + DSHU wordmark + pill + gear).
 *  - `05-mascot-idle`       — **component-level**: `MascotMark(Idle)`.
 *  - `03-os-launcher-display` — **actual OS-surface** runtime capture: the whole
 *    device display after a HOME press. Best-effort.
 *  - Launcher icon (shipped bytes): **source-asset inspection** — the literal
 *    `app/src/main/res/mipmap-<dpi>/ic_launcher.png` assets (already in-repo).
 *    Reliable owner-physical-device QA is the authoritative path for the
 *    launcher icon proper; a clean managed emulator's home screen may not show
 *    it.
 *  - Splash / loading lockup: **pending owner physical-device QA** — the
 *    `InkSplash` / `LoadingLockup` composables are private and startup-transient;
 *    capturing them reliably needs either a production-source exposure (out of
 *    scope) or a timing-fragile real-activity launch. Not force-captured here.
 *
 * Privacy: the `files/debug-allow-capture` marker is honoured exactly as
 * `SecureContent.kt` and `SheetScreenshotTest` do (`BuildConfig.DEBUG && marker
 * exists`). No production security behaviour is weakened; in release builds
 * `BuildConfig.DEBUG` is false so `FLAG_SECURE` stays on. No credentials or
 * sensitive session data are captured.
 */
class BrandVisualEvidenceTest {
    @get:Rule val compose = createComposeRule()

    private val allowCaptureMarker: File
        get() = File(InstrumentationRegistry.getInstrumentation().targetContext.filesDir, "debug-allow-capture")

    private var createdAllowCaptureMarker = false

    @Before
    fun enableDebugCapture() {
        val marker = allowCaptureMarker
        if (!marker.exists()) {
            marker.parentFile?.mkdirs()
            createdAllowCaptureMarker = marker.createNewFile()
        }
    }

    @After
    fun restoreDebugCapture() {
        if (createdAllowCaptureMarker) {
            allowCaptureMarker.delete()
            createdAllowCaptureMarker = false
        }
    }

    /** Component-level: the drawer top row — mascot + DSHU wordmark + pill + gear. */
    @Test
    fun drawerDshuWordmark() {
        compose.setContent {
            DshTheme {
                Box(Modifier.fillMaxSize().safeDrawingPadding()) {
                    DrawerBrandRow(
                        hostName = "10.0.2.2",
                        phase = ConnectionPhase.CONNECTED,
                        onPill = {},
                        onSettings = {},
                    )
                }
            }
        }
        // DrawerBrandRow is static (no infinite animation): waitForIdle is safe.
        compose.waitForIdle()
        // Prove the target wordmark is in the rendered Compose tree before saving evidence.
        // A non-black pixel check alone accepts an all-white display as a valid screenshot.
        compose.onNodeWithText("DSHU").assertIsDisplayed()
        captureDisplay("04-drawer-dshu", requireTargetPixels = true)
    }

    /**
     * Component-level: the in-app mascot at rest. `MascotMark(Idle)` runs an
     * infinite transition, so `waitForIdle()` would never return — settle with a
     * bounded sleep instead and capture the current frame.
     */
    @Test
    fun mascotIdle() {
        compose.setContent {
            DshTheme {
                Box(Modifier.fillMaxSize()) {
                    MascotMark(state = MascotState.Idle, size = 96.dp)
                }
            }
        }
        Thread.sleep(600L)
        captureDisplay("05-mascot-idle")
    }

    /**
     * Actual OS-surface runtime capture: presses HOME and grabs the whole device
     * display via `UiAutomation`. This directly demonstrates the corrected
     * assumption (OS surfaces are capturable). Best-effort and never failing.
     */
    @Test
    fun osLauncherDisplayBestEffort() {
        try {
            val instrumentation = InstrumentationRegistry.getInstrumentation()
            val uiAutomation = instrumentation.uiAutomation
            // UiAutomation.performGlobalAction(ACTION_GLOBAL_HOME): navigate to the
            // home screen (launcher) so the whole display can be captured below.
            uiAutomation.performGlobalAction(1)
            Thread.sleep(800L)
            captureDisplay("03-os-launcher-display")

            // Open the launcher All Apps drawer to expose the installed DeepSHU icon entry.
            // Start at 70% height (above the API 35 gesture nav pill) and wait for launcher animation.
            Thread.sleep(700L)
            val dm = instrumentation.targetContext.resources.displayMetrics
            val midX = (dm.widthPixels / 2).coerceAtLeast(1)
            val startY = ((dm.heightPixels * 0.70f).toInt()).coerceAtLeast(10)
            val endY = ((dm.heightPixels * 0.18f).toInt()).coerceAtLeast(10)
            uiAutomation.executeShellCommand("input swipe $midX $startY $midX $endY 450").close()
            Thread.sleep(1200L)
            captureDisplay("03b-os-launcher-apps")
        } catch (_: Throwable) {
            // evidence only — never fail the acceptance run on a flaky OS capture
        }
    }

    /** Capture the full display; retry transient compositor failures, but still require target pixels. */
    private fun captureDisplay(name: String, requireTargetPixels: Boolean = false) {
        val attempts = if (requireTargetPixels) 3 else 1
        var lastFailure: Throwable? = null
        repeat(attempts) { attempt ->
            var shot: Bitmap? = null
            try {
                val bitmap = InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot()
                shot = bitmap
                val usable = bitmap != null && bitmap.width > 0 && bitmap.height > 0 &&
                    (!requireTargetPixels || bitmap.hasVariedTopContent())
                if (bitmap != null && usable) {
                    val dir = File(InstrumentationRegistry.getInstrumentation().targetContext.filesDir, "sheets").apply { mkdirs() }
                    val saved = File(dir, "$name.png").outputStream().use {
                        bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
                    }
                    if (!saved) throw IllegalStateException("Screenshot PNG compression returned false")
                    return
                }
                if (requireTargetPixels) {
                    lastFailure = AssertionError("Drawer screenshot did not contain varied pixels in the target area")
                }
            } catch (failure: Throwable) {
                lastFailure = failure
            } finally {
                shot?.recycle()
            }
            if (requireTargetPixels && attempt < attempts - 1) Thread.sleep(250L)
        }
        if (requireTargetPixels) {
            throw AssertionError(
                "Drawer screenshot capture failed after $attempts attempts (${lastFailure?.javaClass?.simpleName ?: "no bitmap"})",
                lastFailure,
            )
        }
        // Launcher and mascot captures are evidence only; a flaky OS capture never fails the suite.
    }

    /** The drawer row is at the top of this component screen; reject a flat white/black capture. */
    private fun Bitmap.hasVariedTopContent(): Boolean {
        if (width <= 0 || height <= 0) return false
        val colors = HashSet<Int>()
        val stepsX = 48
        val stepsY = 24
        val targetHeight = (height / 3).coerceAtLeast(1)
        for (yi in 0 until stepsY) {
            val y = ((yi + 0.5f) * targetHeight / stepsY).toInt().coerceIn(0, targetHeight - 1)
            for (xi in 0 until stepsX) {
                val x = ((xi + 0.5f) * width / stepsX).toInt().coerceIn(0, width - 1)
                colors += getPixel(x, y) and 0x00FFFFFF
                if (colors.size >= 4) return true
            }
        }
        return false
    }
}
