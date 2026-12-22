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
}
