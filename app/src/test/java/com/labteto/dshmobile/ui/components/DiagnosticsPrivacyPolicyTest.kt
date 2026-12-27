package com.labteto.dshmobile.ui.components

import com.labteto.dshmobile.connection.AppSettings
import com.labteto.dshmobile.connection.allowsDiagnosticsScreenshots
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Verifies screenshot/privacy policy combinations for Diagnostics and secret screens across build types. */
class DiagnosticsPrivacyPolicyTest {

    @Test
    fun diagnosticsScreenshotsAllowedOnlyWhenFeatureOnAndPrivacyModeOff() {
        assertFalse(AppSettings().allowsDiagnosticsScreenshots())
        assertFalse(AppSettings(allowDiagnosticsScreenshots = false, privacyMode = false).allowsDiagnosticsScreenshots())
        assertFalse(AppSettings(allowDiagnosticsScreenshots = true, privacyMode = true).allowsDiagnosticsScreenshots())
        assertFalse(AppSettings(allowDiagnosticsScreenshots = false, privacyMode = true).allowsDiagnosticsScreenshots())
        assertTrue(AppSettings(allowDiagnosticsScreenshots = true, privacyMode = false).allowsDiagnosticsScreenshots())
    }

    @Test
    fun secureWindowEnforcesProtectionForSecretsAcrossDebugAndReleaseWhileHonoringDiagnosticsSetting() {
        // Release: secret screens (protect = true) remain blocked even if debug marker file exists.
        assertTrue(shouldEnforceSecureWindow(protect = true, isDebugBuild = false, debugAllowCaptureFileExists = false))
        assertTrue(shouldEnforceSecureWindow(protect = true, isDebugBuild = false, debugAllowCaptureFileExists = true))

        // Debug: debug-allow-capture still helps automated visual evidence captures on secret screens.
        assertTrue(shouldEnforceSecureWindow(protect = true, isDebugBuild = true, debugAllowCaptureFileExists = false))
        assertFalse(shouldEnforceSecureWindow(protect = true, isDebugBuild = true, debugAllowCaptureFileExists = true))

        // User-permitted Diagnostics screenshots (protect = false) work in BOTH release and debug.
        assertFalse(shouldEnforceSecureWindow(protect = false, isDebugBuild = false, debugAllowCaptureFileExists = false))
        assertFalse(shouldEnforceSecureWindow(protect = false, isDebugBuild = true, debugAllowCaptureFileExists = false))
    }
}
