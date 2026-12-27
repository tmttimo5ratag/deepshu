package com.labteto.dshmobile.ui.theme

import com.labteto.dshmobile.BuildConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Verifies the side-by-side QA build variant contract so QA APKs (`com.deepshu.mobile.qa`,
 * display name "DeepSHU QA") never collide with `com.deepshu.mobile` or `com.deepshu.mobile.debug`.
 */
class QaSideBySideVariantTest {
    private val appDir: File = listOf(File("app"), File(".")).first { File(it, "src/main/AndroidManifest.xml").isFile }

    @Test
    fun `qa buildType has distinct applicationId, label, deep link scheme and dynamic provider authorities`() {
        val gradleText = File(appDir, "build.gradle.kts").readText()
        assertTrue("Expected qa buildType in build.gradle.kts", gradleText.contains("create(\"qa\")"))
        assertTrue("Expected .qa suffix in qa buildType", gradleText.contains("applicationIdSuffix = \".qa\""))
        assertTrue("Expected .debug suffix preserved in debug buildType", gradleText.contains("applicationIdSuffix = \".debug\""))
        assertTrue("Expected dshmobile-qa scheme in qa buildType", gradleText.contains("manifestPlaceholders[\"dshDeepLinkScheme\"] = \"dshmobile-qa\""))

        val mainManifest = File(appDir, "src/main/AndroidManifest.xml").readText()
        assertTrue("Main manifest must parameterize deep link scheme", mainManifest.contains("android:scheme=\"\${dshDeepLinkScheme}\""))

        val githubManifest = File(appDir, "src/github/AndroidManifest.xml").readText()
        assertTrue(githubManifest.contains("android:authorities=\"\${applicationId}.workspaces\""))
        assertTrue(githubManifest.contains("android:authorities=\"\${applicationId}.exports\""))

        val qaStrings = File(appDir, "src/qa/res/values/strings.xml").readText()
        assertTrue("Expected DeepSHU QA app_name in src/qa", qaStrings.contains(">DeepSHU QA</string>"))
        assertTrue("Expected translatable=false on app_name", qaStrings.contains("translatable=\"false\""))

        val mainStrings = File(appDir, "src/main/res/values/strings.xml").readText()
        assertTrue("Base app_name must stay DeepSHU", mainStrings.contains(">DeepSHU</string>"))
    }

    @Test
    fun `active BuildConfig reflects exact buildType package without cross-variant spoofing`() {
        when (BuildConfig.BUILD_TYPE) {
            "qa" -> {
                assertEquals("com.deepshu.mobile.qa", BuildConfig.APPLICATION_ID)
                assertNotEquals("com.deepshu.mobile", BuildConfig.APPLICATION_ID)
                assertNotEquals("com.deepshu.mobile.debug", BuildConfig.APPLICATION_ID)
            }
            "debug" -> assertEquals("com.deepshu.mobile.debug", BuildConfig.APPLICATION_ID)
            "release" -> assertEquals("com.deepshu.mobile", BuildConfig.APPLICATION_ID)
        }
    }
}
