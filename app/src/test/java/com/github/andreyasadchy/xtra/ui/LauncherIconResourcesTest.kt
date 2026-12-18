package com.github.andreyasadchy.xtra.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class LauncherIconResourcesTest {

    private val projectRoot: File = File(".").absoluteFile.resolve("..").normalize()

    @Test
    fun `manifest uses dedicated round launcher icon`() {
        val manifest = projectFile("app/src/main/AndroidManifest.xml").readText()

        assertTrue(manifest.contains("android:icon=\"@mipmap/ic_launcher\""))
        assertTrue(manifest.contains("android:roundIcon=\"@mipmap/ic_launcher_round\""))
    }

    @Test
    fun `adaptive launcher icons put the Svaga+ artwork on its dark background`() {
        val iconXml = projectFile("app/src/main/res/mipmap-anydpi-v26/ic_launcher.xml").readText()
        val roundIconXml = projectFile("app/src/main/res/mipmap-anydpi-v26/ic_launcher_round.xml").readText()

        assertTrue(iconXml.contains("@color/ic_launcher_background"))
        assertTrue(iconXml.contains("@mipmap/ic_launcher_foreground"))
        // No themed silhouette: a monochrome layer would show the old ThystTV gem.
        assertFalse(iconXml.contains("<monochrome"))

        assertEquals(iconXml.trim(), roundIconXml.trim())
    }

    @Test
    fun `release and dev builds ship every launcher png`() {
        val densities = listOf("mdpi", "hdpi", "xhdpi", "xxhdpi", "xxxhdpi")
        val icons = listOf("ic_launcher", "ic_launcher_round", "ic_launcher_foreground")

        for (sourceSet in listOf("main", "debug")) {
            for (density in densities) {
                for (icon in icons) {
                    val file = projectFile("app/src/$sourceSet/res/mipmap-$density/$icon.png")
                    assertTrue("missing $file", file.exists())
                }
            }
        }
    }

    @Test
    fun `notification icon uses vector drawable without shadowing pngs`() {
        val vectorXml = projectFile("app/src/main/res/drawable/notification_icon.xml").readText()
        assertTrue(vectorXml.contains("<vector"))
        assertFalse("avoid API 24+ evenOdd in notification smallIcon", vectorXml.contains("evenOdd"))

        val densities = listOf("mdpi", "hdpi", "xhdpi", "xxhdpi", "xxxhdpi")
        for (sourceSet in listOf("main", "debug")) {
            for (density in densities) {
                val legacyPng = projectFile("app/src/$sourceSet/res/drawable-$density/notification_icon.png")
                assertFalse("legacy png shadows vector: $legacyPng", legacyPng.exists())
            }
        }
    }

    private fun projectFile(relativePath: String): File {
        return projectRoot.resolve(relativePath)
    }
}
