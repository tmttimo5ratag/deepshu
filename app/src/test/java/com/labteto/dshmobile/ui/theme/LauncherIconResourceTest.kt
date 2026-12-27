package com.labteto.dshmobile.ui.theme

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

/**
 * Prevents Android AAPT2 `STRING_TOO_LARGE` corruption in launcher and notification VectorDrawables
 * and ensures all adaptive/legacy launcher densities stay wired to DeepSHU v1.1 icons.
 */
class LauncherIconResourceTest {

    private val resRoot: File =
        File("src/main/res").let { if (it.isDirectory) it else File("app/src/main/res") }

    private val manifestFile: File =
        File("src/main/AndroidManifest.xml").let { if (it.isFile) it else File("app/src/main/AndroidManifest.xml") }

    @Test
    fun allVectorDrawablesStayWellBelowAapt2StringLimit() {
        val drawableDirs = resRoot.listFiles { file ->
            file.isDirectory && file.name.startsWith("drawable")
        }.orEmpty()
        assertTrue("expected at least one drawable directory", drawableDirs.isNotEmpty())

        val androidNs = "http://schemas.android.com/apk/res/android"
        val factory = DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true }
        val builder = factory.newDocumentBuilder()

        val checked = mutableListOf<String>()
        for (dir in drawableDirs) {
            for (xml in dir.listFiles { f -> f.isFile && f.extension == "xml" }.orEmpty()) {
                val doc = builder.parse(xml)
                if (doc.documentElement.tagName != "vector") continue
                checked += xml.name
                val paths = doc.getElementsByTagName("path")
                assertTrue("${xml.name} must contain at least one <path>", paths.length > 0)
                for (i in 0 until paths.length) {
                    val elem = paths.item(i) as org.w3c.dom.Element
                    val pathData = elem.getAttributeNS(androidNs, "pathData")
                    assertFalse("${xml.name} path[$i] must not contain STRING_TOO_LARGE", pathData.contains("STRING_TOO_LARGE"))
                    assertTrue(
                        "${xml.name} path[$i] length=${pathData.length} must stay < 32000 for AAPT2",
                        pathData.isNotBlank() && pathData.length < 32_000,
                    )
                }
            }
        }
        assertTrue("ic_launcher_foreground.xml" in checked)
        assertTrue("ic_launcher_monochrome.xml" in checked)
        assertTrue("ic_notification_small.xml" in checked)
    }

    @Test
    fun adaptiveAndLegacyLauncherResourcesMatchManifest() {
        val manifest = manifestFile.readText()
        assertTrue(manifest.contains("""android:icon="@mipmap/ic_launcher""""))
        assertTrue(manifest.contains("""android:roundIcon="@mipmap/ic_launcher_round""""))

        for (fileName in listOf("ic_launcher.xml", "ic_launcher_round.xml")) {
            val adaptive = File(resRoot, "mipmap-anydpi-v26/$fileName")
            assertTrue("missing mipmap-anydpi-v26/$fileName", adaptive.isFile)
            val text = adaptive.readText()
            assertTrue(text.contains("@color/ic_launcher_background"))
            assertTrue(text.contains("@drawable/ic_launcher_foreground"))
            assertTrue(text.contains("@drawable/ic_launcher_monochrome"))
        }

        for (dpi in listOf("mdpi", "hdpi", "xhdpi", "xxhdpi", "xxxhdpi")) {
            assertTrue("missing mipmap-$dpi/ic_launcher.png", File(resRoot, "mipmap-$dpi/ic_launcher.png").isFile)
            assertTrue("missing mipmap-$dpi/ic_launcher_round.png", File(resRoot, "mipmap-$dpi/ic_launcher_round.png").isFile)
        }
    }
}
