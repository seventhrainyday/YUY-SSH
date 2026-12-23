package com.yuy.ssh.ui.sftp

import android.graphics.Bitmap
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import com.yuy.ssh.session.TransferDirection
import com.yuy.ssh.session.TransferState
import com.yuy.ssh.session.TransferUi
import com.yuy.ssh.ssh.SftpEntry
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

/**
 * Renders the real Compose SFTP screen with Robolectric native graphics and saves
 * PNG screenshots under docs/screenshots/ (not a device screenshot — see docs).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SftpScreenshotTest {

    @get:Rule
    val rule = createComposeRule()

    private fun sampleState() = SftpUiState(
        connected = true,
        home = "/home/deploy",
        path = "/home/deploy",
        entries = SftpFormat.filterAndSort(
            listOf(
            SftpEntry("logs", "/home/deploy/logs", isDir = true, size = 0, modifiedAt = 1_733_000_000_000, permissions = 0x1ED),
            SftpEntry("backup", "/home/deploy/backup", isDir = true, size = 0, modifiedAt = 1_732_900_000_000, permissions = 0x1ED),
            SftpEntry("deploy.sh", "/home/deploy/deploy.sh", isDir = false, size = 2048, modifiedAt = 1_733_100_000_000, permissions = 0x1A4),
            SftpEntry("app.log", "/home/deploy/app.log", isDir = false, size = 5_242_880, modifiedAt = 1_733_150_000_000, permissions = 0x1A4),
            SftpEntry("nginx.conf", "/home/deploy/nginx.conf", isDir = false, size = 1630, modifiedAt = 1_733_120_000_000, permissions = 0x1A4),
            SftpEntry("screenshot.png", "/home/deploy/screenshot.png", isDir = false, size = 350_000, modifiedAt = 1_733_050_000_000, permissions = 0x1A4),
            SftpEntry("dist.tar.gz", "/home/deploy/dist.tar.gz", isDir = false, size = 41_000_000, modifiedAt = 1_733_010_000_000, permissions = 0x1A4),
            SftpEntry("current", "/home/deploy/current", isDir = true, isSymlink = true, linkTarget = "/srv/app/release-42", size = 0, modifiedAt = 1_733_160_000_000, permissions = 0x1FF),
            ),
            query = "", showHidden = false, sort = SftpSort.NAME, ascending = true,
        ),
    )

    private fun sampleTransfers() = listOf(
        TransferUi(
            id = 1, name = "app.log", direction = TransferDirection.DOWNLOAD,
            remotePath = "/home/deploy/app.log", totalBytes = 5_242_880, transferredBytes = 2_097_152,
            state = TransferState.RUNNING, speedBps = 900_000, etaSeconds = 3,
        ),
    )

    private fun save(name: String, capture: () -> Bitmap) {
        val base = File(System.getProperty("user.dir") ?: ".")
        val dir = File(base.parentFile ?: base, "docs/screenshots")
        dir.mkdirs()
        val bmp = capture()
        val outFile = File(dir, name)
        FileOutputStream(outFile).use { out -> bmp.compress(Bitmap.CompressFormat.PNG, 100, out) }
    }

    @Test
    fun sftp_list_dark() {
        rule.setContent {
            YuySshTheme(themeMode = ThemeMode.DARK) {
                Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    SftpContent(state = sampleState(), transfers = sampleTransfers())
                }
            }
        }
        rule.waitForIdle()
        save("sftp-list-dark.png") { rule.onRoot().captureToImage().asAndroidBitmap() }
    }

    @Test
    fun sftp_list_light() {
        rule.setContent {
            YuySshTheme(themeMode = ThemeMode.LIGHT) {
                Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    SftpContent(state = sampleState(), transfers = sampleTransfers())
                }
            }
        }
        rule.waitForIdle()
        save("sftp-list-light.png") { rule.onRoot().captureToImage().asAndroidBitmap() }
    }

    @Test
    fun sftp_selection_dark() {
        val st = sampleState().copy(
            selection = setOf("/home/deploy/app.log", "/home/deploy/nginx.conf"),
        )
        rule.setContent {
            YuySshTheme(themeMode = ThemeMode.DARK) {
                Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    SftpContent(state = st, transfers = emptyList())
                }
            }
        }
        rule.waitForIdle()
        save("sftp-selection-dark.png") { rule.onRoot().captureToImage().asAndroidBitmap() }
    }

    @Test
    fun sftp_dual_pane_dark() {
        // 6D: 双栏渲染（左栏选中两个文件，右栏在 /etc）
        val right = SftpPane(
            path = "/etc",
            entries = SftpFormat.filterAndSort(
                listOf(
                    SftpEntry("nginx", "/etc/nginx", isDir = true, size = 0, modifiedAt = 1_733_000_000_000),
                    SftpEntry("hosts", "/etc/hosts", isDir = false, size = 220, modifiedAt = 1_733_000_000_000),
                    SftpEntry("ssh", "/etc/ssh", isDir = true, size = 0, modifiedAt = 1_733_000_000_000),
                ),
                query = "", showHidden = false, sort = SftpSort.NAME, ascending = true,
            ),
        )
        val st = sampleState().copy(
            dual = true,
            selection = setOf("/home/deploy/app.log"),
            second = right,
        )
        rule.setContent {
            YuySshTheme(themeMode = ThemeMode.DARK) {
                Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    SftpDualContent(state = st)
                }
            }
        }
        rule.waitForIdle()
        save("sftp-dual-dark.png") { rule.onRoot().captureToImage().asAndroidBitmap() }
    }

    @Test
    fun sftp_dual_pane_with_local_pane_dark() {
        // 6D.1: 右栏切到本机（SAF 目录）
        val local = LocalPane(
            treeUri = "content://com.android.externalstorage.documents/tree/primary%3ADownload",
            dirUri = "content://com.android.externalstorage.documents/tree/primary%3ADownload/document/primary%3ADownload",
            dirName = "Download",
            entries = listOf(
                LocalEntry("backup", "content://x/backup", isDir = true, size = 0, modifiedAt = 1_733_000_000_000),
                LocalEntry("notes.txt", "content://x/notes.txt", isDir = false, size = 1024, modifiedAt = 1_733_000_000_000),
            ),
            selection = setOf("content://x/notes.txt"),
        )
        val st = sampleState().copy(dual = true, localMode = true, local = local)
        rule.setContent {
            YuySshTheme(themeMode = ThemeMode.DARK) {
                Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    SftpDualContent(state = st)
                }
            }
        }
        rule.waitForIdle()
        save("sftp-dual-local-dark.png") { rule.onRoot().captureToImage().asAndroidBitmap() }
    }
}
