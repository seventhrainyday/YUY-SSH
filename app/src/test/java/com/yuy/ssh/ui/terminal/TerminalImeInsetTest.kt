package com.yuy.ssh.ui.terminal

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import com.yuy.ssh.ui.theme.ThemeMode
import com.yuy.ssh.ui.theme.YuySshTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Regression: with the IME open, the terminal's last line and the KeyboardBar must sit
 * above the IME inset (TerminalScreen applies terminalImeExtraPadding).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class TerminalImeInsetTest {

    @get:Rule
    val rule = createComposeRule()

    @Test
    fun keyboard_bar_and_last_line_above_ime_inset() {
        val imePx = 900
        val navPx = 48
        rule.setContent {
            YuySshTheme(themeMode = ThemeMode.DARK) {
                Box(Modifier.fillMaxSize().testTag("root")) {
                    Column(
                        Modifier.fillMaxSize()
                            .padding(bottom = terminalImeExtraPadding(imePx, navPx)),
                    ) {
                        Text("demo@yuy:~$ ls", modifier = Modifier.testTag("lastline"))
                        Spacer(Modifier.weight(1f))
                        Row(Modifier.fillMaxWidth().height(48.dp).testTag("kbar")) { Text("Ctrl") }
                    }
                }
            }
        }
        rule.waitForIdle()
        val root = rule.onNodeWithTag("root").fetchSemanticsNode().boundsInRoot
        val kbar = rule.onNodeWithTag("kbar").fetchSemanticsNode().boundsInRoot
        val last = rule.onNodeWithTag("lastline").fetchSemanticsNode().boundsInRoot
        val insetTop = root.bottom - (imePx - navPx)
        assertTrue("kbar bottom ${kbar.bottom} must be above IME inset top $insetTop", kbar.bottom <= insetTop + 1f)
        assertTrue("lastline must be above kbar", last.bottom <= kbar.top + 1f)
    }

    /**
     * Trime before its first-run setup reports an IME inset as tall as the whole window
     * (1232 px on a 1280 px screen) — reserving that squeezed the terminal to one row and the
     * screen went blank. Such an inset must be ignored.
     */
    @Test
    fun whole_window_ime_inset_is_ignored() {
        var got: androidx.compose.ui.unit.Dp? = null
        rule.setContent {
            YuySshTheme(themeMode = ThemeMode.DARK) {
                got = terminalImeExtraPadding(imeBottomPx = 1232, navBottomPx = 96, windowHeightPx = 1280)
            }
        }
        rule.waitForIdle()
        assertTrue("whole-window IME inset must be ignored, got ${got?.value}", got != null && got!!.value == 0f)
    }

    /** A normal IME inset (Trime after setup: 676 px of 1280 px) still reserves space. */
    @Test
    fun normal_ime_inset_reserves_space() {
        var got: androidx.compose.ui.unit.Dp? = null
        rule.setContent {
            YuySshTheme(themeMode = ThemeMode.DARK) {
                got = terminalImeExtraPadding(imeBottomPx = 676, navBottomPx = 96, windowHeightPx = 1280)
            }
        }
        rule.waitForIdle()
        assertTrue("normal IME inset must still reserve space, got ${got?.value}", got != null && got!!.value > 0f)
    }

    /** Baidu IME is a legitimately tall keyboard: 775 px of 1280 px (60.5%) must still be accepted. */
    @Test
    fun tall_baidu_ime_inset_still_accepted() {
        var got: androidx.compose.ui.unit.Dp? = null
        rule.setContent {
            YuySshTheme(themeMode = ThemeMode.DARK) {
                got = terminalImeExtraPadding(imeBottomPx = 775, navBottomPx = 96, windowHeightPx = 1280)
            }
        }
        rule.waitForIdle()
        assertTrue("tall (60.5%) IME inset must be accepted, got ${got?.value}", got != null && got!!.value > 0f)
    }
}
