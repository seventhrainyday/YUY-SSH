package com.yuy.ssh.ui.tools

import android.graphics.Bitmap
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import com.yuy.ssh.ui.theme.ThemeMode
import com.yuy.ssh.ui.theme.YuySshTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.FileOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ToolsScreenshotTest {

    @get:Rule
    val rule = createComposeRule()

    private fun save(name: String, capture: () -> Bitmap) {
        val base = File(System.getProperty("user.dir") ?: ".")
        val dir = File(base.parentFile ?: base, "docs/screenshots")
        dir.mkdirs()
        val bmp = capture()
        FileOutputStream(File(dir, name)).use { out -> bmp.compress(Bitmap.CompressFormat.PNG, 100, out) }
    }

    @Test
    fun tools_dark() {
        rule.setContent {
            YuySshTheme(themeMode = ThemeMode.DARK) {
                Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    ToolsContent(counts = ToolCounts(snippets = 4, forwards = 3, forwardsRunning = 1, identities = 2, knownHosts = 5, proxies = 1))
                }
            }
        }
        rule.waitForIdle()
        save("tools-dark.png") { rule.onRoot().captureToImage().asAndroidBitmap() }
    }

    @Test
    fun tools_light() {
        rule.setContent {
            YuySshTheme(themeMode = ThemeMode.LIGHT) {
                Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    ToolsContent(counts = ToolCounts(snippets = 4, forwards = 3, forwardsRunning = 1, identities = 2, knownHosts = 5, proxies = 1))
                }
            }
        }
        rule.waitForIdle()
        save("tools-light.png") { rule.onRoot().captureToImage().asAndroidBitmap() }
    }
}
