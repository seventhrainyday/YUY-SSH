package com.yuy.ssh.ui.terminal

import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * 1.7.1 regression (layout contract): rounded clip must sit OUTSIDE the content padding, so an
 * 80-column line (marker 'A' first, 'Z' last) keeps ink inside the padding band and is never
 * clipped by the corner/edges across font-size / letter-spacing / line-height variations.
 *
 * NOTE: the real termlib `Terminal` composable needs the JNI library `jni_cb_term`, which is not
 * available in Robolectric JVM tests, so this test renders the same layout contract (clip ->
 * padding -> monospace 80-col text) instead of the emulator-backed Terminal. Device-side
 * verification lives in docs/HOTFIX-ime.md (1.7.1).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w360dp-h640dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class TerminalClipRegressionTest {

    @get:Rule
    val rule = createComposeRule()

    private fun render(pad: Dp, fontSize: Int, letterSpacingSp: Float, lineHeightSp: Float, tag: String): Bitmap {
        val line = "A" + "x".repeat(78) + "Z"
        rule.setContent {
            Box(Modifier.fillMaxSize().background(Color.Black).padding(12.dp)) {
                Box(
                    Modifier.fillMaxSize().testTag(tag)
                        .clip(RoundedCornerShape(20.dp))
                        .background(Color.Black)
                ) {
                    Box(Modifier.fillMaxSize().padding(pad)) {
                        Text(
                            text = line,
                            color = Color.White,
                            fontFamily = FontFamily.Monospace,
                            fontSize = fontSize.sp,
                            letterSpacing = letterSpacingSp.sp,
                            lineHeight = lineHeightSp.sp,
                            maxLines = 3,
                        )
                    }
                }
            }
        }
        rule.waitForIdle()
        return rule.onNodeWithTag(tag).captureToImage().asAndroidBitmap()
    }

    private fun inkBounds(bmp: Bitmap): IntArray {
        var minX = Int.MAX_VALUE
        var maxX = -1
        var minY = Int.MAX_VALUE
        var maxY = -1
        var y = 0
        while (y < bmp.height) {
            var x = 0
            while (x < bmp.width) {
                val c = bmp.getPixel(x, y)
                val lum = ((c shr 16 and 0xFF) + (c shr 8 and 0xFF) + (c and 0xFF)) / 3
                if (lum > 110) {
                    if (x < minX) minX = x
                    if (x > maxX) maxX = x
                    if (y < minY) minY = y
                    if (y > maxY) maxY = y
                }
                x++
            }
            y++
        }
        return intArrayOf(minX, maxX, minY, maxY)
    }

    private fun runCase(pad: Dp, fontSize: Int, ls: Float, lh: Float, tag: String) {
        val bmp = render(pad, fontSize, ls, lh, tag)
        val b = inkBounds(bmp)
        val padPx = (pad.value * 3).toInt() // xxhdpi
        assertTrue("$tag: no ink rendered", b[1] >= 0)
        // ink stays inside the padding band (1px tolerance for antialiasing)
        assertTrue("$tag: ink at x=${b[0]} < pad $padPx", b[0] >= padPx - 1)
        assertTrue("$tag: ink at y=${b[2]} < pad $padPx", b[2] >= padPx - 1)
        // nothing painted on the outer edge columns (would be clipped by the rounded corner)
        assertTrue("$tag: ink touches right edge (maxX=${b[1]}/${bmp.width})", b[1] <= bmp.width - padPx)
        assertTrue("$tag: ink touches bottom edge (maxY=${b[3]}/${bmp.height})", b[3] <= bmp.height - padPx)
    }

    @Test
    fun default_metrics_keep_80col_line_inside_padding() = runCase(10.dp, 12, 0f, 16f, "c1")

    @Test
    fun larger_line_height_keeps_line_inside_padding() = runCase(10.dp, 12, 0f, 24f, "c2")

    @Test
    fun positive_letter_spacing_keeps_line_inside_padding() = runCase(10.dp, 11, 2.5f, 16f, "c3")

    @Test
    fun negative_letter_spacing_and_small_font_keep_line_inside_padding() = runCase(10.dp, 10, -0.5f, 14f, "c4")
}
