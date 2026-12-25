package com.labteto.dshmobile.ui.screens.main

import android.graphics.Bitmap
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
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
 * C08 — F05-R.1 minimal visual-evidence capture.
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
 * PNG in `files/sheets`. This is **evidence capture, not a behavioural
 * assertion**: a flaky capture never fails the acceptance run, and the existing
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
                Box(Modifier.fillMaxSize()) {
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
        captureDisplay("04-drawer-dshu")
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
            // UiAutomation.performGlobalAction(ACTION_GLOBAL_HOME): navigate to the
            // home screen (launcher) so the whole display can be captured below.
            // 1 == AccessibilityGlobalAction.ACTION_GLOBAL_HOME (system constant;
            // the class itself is @SystemApi and not exposed in the compileSdk jar).
            InstrumentationRegistry.getInstrumentation().uiAutomation.performGlobalAction(1)
            Thread.sleep(800L)
            captureDisplay("03-os-launcher-display")
        } catch (_: Throwable) {
            // evidence only — never fail the acceptance run on a flaky OS capture
        }
    }

    /** Best-effort whole-display capture to `files/sheets/`; never throws, never fails the run. */
    private fun captureDisplay(name: String) {
        try {
            val shot = InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot()
            if (shot != null && shot.hasVisibleContent()) {
                val dir = File(InstrumentationRegistry.getInstrumentation().targetContext.filesDir, "sheets").apply { mkdirs() }
                File(dir, "$name.png").outputStream().use { shot.compress(Bitmap.CompressFormat.PNG, 100, it) }
            }
            shot?.recycle()
        } catch (_: Throwable) {
            // evidence only — a flaky capture must not fail the acceptance run
        }
    }

    private fun Bitmap.hasVisibleContent(): Boolean {
        if (width <= 0 || height <= 0) return false
        val steps = 5
        for (yi in 0 until steps) {
            val y = ((yi + 0.5f) * height / steps).toInt().coerceIn(0, height - 1)
            for (xi in 0 until steps) {
                val x = ((xi + 0.5f) * width / steps).toInt().coerceIn(0, width - 1)
                if ((getPixel(x, y) and 0x00FFFFFF) != 0) return true
            }
        }
        return false
    }
}
