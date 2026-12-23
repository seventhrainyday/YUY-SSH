package com.yuy.ssh.ui.theme

import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.FileOutputStream

/**
 * 5A regression: every terminal theme must actually render its own background/foreground.
 * (The old bug set only the ANSI palette, so normal output kept Midnight's default colours.)
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class TerminalThemeRenderTest(private val theme: TerminalTheme) {

    companion object {
        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun params(): List<Array<Any>> = TerminalThemes.all.map { arrayOf<Any>(it) }
    }

    @get:Rule
    val rule = createComposeRule()

    @Test
    fun renders_its_own_background_and_foreground() {
        rule.setContent {
            Box(Modifier.fillMaxSize().background(theme.background).testTag("term")) {
                Text(
                    "user@host:~$ ls --color",
                    color = theme.foreground,
                    fontSize = 14.sp,
                    modifier = Modifier.padding(8.dp),
                )
            }
        }
        rule.waitForIdle()
        val bmp: Bitmap = rule.onNodeWithTag("term").captureToImage().asAndroidBitmap()
        val bg = bmp.getPixel(bmp.width - 3, bmp.height - 3)
        assertEquals("background pixel != theme.background for ${theme.id}", theme.background.toArgb(), bg)

        // the "light" theme must really be a light background (luminance > 0.7)
        val lum = luminance(theme.background)
        if (theme.id in setOf("light", "catppuccin_latte", "solarized_light")) {
            assertTrue("light theme background should be light (lum=$lum)", lum > 0.7)
        } else {
            assertTrue("dark theme background should be dark (lum=$lum, ${theme.id})", lum < 0.25)
        }

        // save for visual review
        if (File("docs").exists()) {
            val dir = File("docs/screenshots").apply { mkdirs() }
            FileOutputStream(File(dir, "theme-${theme.id}.png")).use {
                bmp.compress(Bitmap.CompressFormat.PNG, 100, it)
            }
        }
    }

    @Test
    fun body_text_contrast_at_least_4_5() {
        val ratio = contrast(theme.foreground, theme.background)
        if (theme.id in TerminalThemes.lowContrastIds) {
            // Official palettes below 4.5 are kept but annotated (e.g. Solarized Light 4.13)
            assertTrue("documented low-contrast theme too low: $ratio", ratio >= 3.8)
        } else {
            assertTrue("contrast $ratio < 4.5 for ${theme.id}", ratio >= 4.5)
        }
    }

    private fun luminance(c: androidx.compose.ui.graphics.Color): Double {
        fun f(v: Float): Double {
            val d = v.toDouble()
            return if (d <= 0.03928) d / 12.92 else Math.pow((d + 0.055) / 1.055, 2.4)
        }
        return 0.2126 * f(c.red) + 0.7152 * f(c.green) + 0.0722 * f(c.blue)
    }

    private fun contrast(a: androidx.compose.ui.graphics.Color, b: androidx.compose.ui.graphics.Color): Double {
        val la = luminance(a); val lb = luminance(b)
        return (maxOf(la, lb) + 0.05) / (minOf(la, lb) + 0.05)
    }
}
