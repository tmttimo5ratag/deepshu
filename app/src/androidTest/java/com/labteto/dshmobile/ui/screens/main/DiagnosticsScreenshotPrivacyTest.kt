package com.labteto.dshmobile.ui.screens.main

import android.graphics.Bitmap
import android.os.Build
import android.view.WindowManager
import android.view.inspector.WindowInspector
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.platform.app.InstrumentationRegistry
import com.labteto.dshmobile.core.wire.RpcResult
import com.labteto.dshmobile.ui.components.dsDialogWindow
import com.labteto.dshmobile.ui.theme.DshTheme
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import java.io.File

/**
 * Verifies real Android FLAG_SECURE window flags and real display capture on Diagnostics
 * bottom sheet and fullscreen dialog under protected vs user-allowed settings, without relying
 * on `files/debug-allow-capture`.
 */
class DiagnosticsScreenshotPrivacyTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private val allowCaptureMarker: File
        get() = File(InstrumentationRegistry.getInstrumentation().targetContext.filesDir, "debug-allow-capture")

    private var removedExistingMarker = false

    @Before
    fun ensureNoDebugCaptureMarker() {
        if (allowCaptureMarker.exists()) {
            removedExistingMarker = allowCaptureMarker.delete()
        }
    }

    @After
    fun restoreMarkerIfNeeded() {
        if (removedExistingMarker) {
            allowCaptureMarker.parentFile?.mkdirs()
            allowCaptureMarker.createNewFile()
            removedExistingMarker = false
        }
    }

    private fun fakeController(): Pair<DiagnosticsRepository, DiagnosticsController> {
        val gateway = object : DiagnosticsRpcGateway {
            override fun isCurrent(): Boolean = true
            override suspend fun callDiagnostics(session: String, operation: String, argument: String): RpcResult<String> =
                RpcResult.Ok("""{"mode":"off","rows":[]}""")
            override suspend fun callTelemetry(endpoint: String, session: String): RpcResult<JsonElement> =
                RpcResult.Ok(JsonObject(emptyMap()))
        }
        val repo = DiagnosticsRepository(gateway)
        val ctrl = DiagnosticsController(
            repository = repo,
            sessionId = "S-PRIV",
            lead = true,
            clockMs = { 0L },
            formatSyncTime = { "12:00:00" },
            pollIntervalMs = 60_000L,
        )
        return repo to ctrl
    }

    private fun anyWindowHasSecureFlag(): Boolean {
        var hasSecure = false
        compose.runOnIdle {
            val activityFlagged = (compose.activity.window.attributes.flags and WindowManager.LayoutParams.FLAG_SECURE) != 0
            val dialogFlagged = if (Build.VERSION.SDK_INT >= 29) {
                WindowInspector.getGlobalWindowViews().any { root ->
                    val flags = root.dsDialogWindow()?.attributes?.flags ?: 0
                    (flags and WindowManager.LayoutParams.FLAG_SECURE) != 0
                }
            } else {
                false
            }
            hasSecure = activityFlagged || dialogFlagged
        }
        return hasSecure
    }

    @Test
    fun bottomSheetAndFullscreenUpdateFlagSecureAcrossSettingAndPrivacyModeAndHostSwitch() {
        var allowCapture by mutableStateOf(false)
        var privacyMode by mutableStateOf(false)
        var hostName by mutableStateOf("Host A")
        val (repo, ctrl) = fakeController()

        compose.setContent {
            DshTheme {
                DiagnosticsSheetBody(
                    controller = ctrl,
                    repository = repo,
                    id = "S-PRIV",
                    targetName = "Sesi utama · S-PRIV",
                    capacity = "0 worker aktif",
                    agents = emptyList(),
                    parentSessionId = "S-PRIV",
                    hostName = hostName,
                    connectionPhase = "CONNECTED",
                    allowCapture = allowCapture,
                    privacyMode = privacyMode,
                    onTarget = {},
                    onDismiss = {},
                    onDraft = {},
                )
            }
        }
        compose.waitForIdle()

        // Default: Diagnostics bottom sheet must enforce FLAG_SECURE even without Privacy Mode.
        compose.onNodeWithText("Diagnostik").assertIsDisplayed()
        compose.onNodeWithText("Sesi utama · S-PRIV · Tangkapan layar · Diblokir (nonaktif di Pengaturan)").assertIsDisplayed()
        assertTrue("Bottom sheet should have FLAG_SECURE by default", anyWindowHasSecureFlag())

        // Turn ON Diagnostics screenshots (Privacy Mode OFF) -> FLAG_SECURE clears immediately.
        allowCapture = true
        compose.waitForIdle()
        compose.onNodeWithText("Sesi utama · S-PRIV · Tangkapan layar · Diizinkan (Mode privasi nonaktif)").assertIsDisplayed()
        assertFalse("Bottom sheet should clear FLAG_SECURE when Diagnostics screenshots allowed", anyWindowHasSecureFlag())

        // Expand to fullscreen -> FLAG_SECURE stays OFF and real display screenshot contains non-blank pixels.
        compose.onNodeWithText("Perluas").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Tangkapan layar · Diizinkan (Mode privasi nonaktif)").assertIsDisplayed()
        assertFalse("Fullscreen Diagnostics should not set FLAG_SECURE when allowed", anyWindowHasSecureFlag())

        val bitmap: Bitmap? = InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot()
        try {
            assertNotNull("Allowed Diagnostics screen should produce non-null screenshot", bitmap)
            assertTrue("Allowed Diagnostics screenshot should have varied non-blank pixels", bitmap != null && bitmap.hasVariedContent())
            if (bitmap != null) {
                val outDir = File(InstrumentationRegistry.getInstrumentation().targetContext.filesDir, "sheets").apply { mkdirs() }
                File(outDir, "06-diagnostics-allowed.png").outputStream().use {
                    bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
                }
            }
        } finally {
            bitmap?.recycle()
        }

        // Switching active host while allowed keeps screenshot unlocked.
        hostName = "Host B"
        compose.waitForIdle()
        assertFalse("Host switch must not re-enable FLAG_SECURE when allowed", anyWindowHasSecureFlag())

        // Turning Privacy Mode ON overrides allowCapture -> FLAG_SECURE returns on fullscreen & bottom sheet.
        privacyMode = true
        compose.waitForIdle()
        compose.onNodeWithText("Tangkapan layar · Diblokir (Mode privasi aktif)").assertIsDisplayed()
        assertTrue("Privacy Mode must force FLAG_SECURE even when allowCapture=true", anyWindowHasSecureFlag())

        // Minimize back to bottom sheet -> still protected.
        compose.onNodeWithText("Perkecil").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Sesi utama · S-PRIV · Tangkapan layar · Diblokir (Mode privasi aktif)").assertIsDisplayed()
        assertTrue("Minimized bottom sheet must keep FLAG_SECURE under Privacy Mode", anyWindowHasSecureFlag())
    }

    private fun Bitmap.hasVariedContent(): Boolean {
        if (width <= 0 || height <= 0) return false
        val colors = HashSet<Int>()
        for (yi in 0 until 24) {
            val y = ((yi + 0.5f) * height / 24).toInt().coerceIn(0, height - 1)
            for (xi in 0 until 24) {
                val x = ((xi + 0.5f) * width / 24).toInt().coerceIn(0, width - 1)
                colors += getPixel(x, y) and 0x00FFFFFF
                if (colors.size >= 4) return true
            }
        }
        return false
    }
}
