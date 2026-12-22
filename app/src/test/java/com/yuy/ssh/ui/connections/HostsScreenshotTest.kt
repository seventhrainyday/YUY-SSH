package com.yuy.ssh.ui.connections

import android.graphics.Bitmap
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import com.yuy.ssh.data.entity.ConnectionEntity
import com.yuy.ssh.data.entity.GroupEntity
import com.yuy.ssh.data.entity.TagEntity
import com.yuy.ssh.data.model.ConnectionWithTags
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
class HostsScreenshotTest {

    @get:Rule
    val rule = createComposeRule()

    private val now = System.currentTimeMillis()
    private val day = 86_400_000L

    private fun cw(
        id: Long, name: String, user: String, host: String, port: Int, groupId: Long?,
        favorite: Boolean = false, expireAt: Long? = null, lastUsedAt: Long? = null,
        vendor: String = "", region: String = "", tags: List<String> = emptyList(),
    ) = ConnectionWithTags(
        connection = ConnectionEntity(
            id = id, name = name, host = host, port = port, username = user,
            groupId = groupId, isFavorite = favorite, expireAt = expireAt, lastUsedAt = lastUsedAt,
            vendor = vendor, region = region, createdAt = 0, updatedAt = 0,
        ),
        tags = tags.mapIndexed { i, t -> TagEntity(id = (i + 1).toLong(), name = t) },
    )

    private fun state() = ConnectionsUiState(
        connections = listOf(
            cw(1, "prod-web-01", "deploy", "203.0.113.10", 22, groupId = 1, favorite = true,
                expireAt = now + 3 * day, lastUsedAt = now - 2 * 3_600_000, vendor = "阿里云", region = "新加坡",
                tags = listOf("web", "nginx")),
            cw(2, "db-main", "root", "203.0.113.20", 2222, groupId = 1,
                expireAt = now - 2 * day, lastUsedAt = now - 5 * 86_400_000, vendor = "腾讯云", region = "上海",
                tags = listOf("db")),
            cw(3, "edge-node", "ubuntu", "2001:db8::1", 22, groupId = null, lastUsedAt = now - 30_000,
                region = "香港"),
        ),
        groups = listOf(GroupEntity(id = 1, name = "生产")),
        totalCount = 3,
        loading = false,
        statuses = mapOf(
            1L to HostStatus(online = true, latencyMs = 42, checkedAt = now),
            2L to HostStatus(online = false, checkedAt = now),
        ),
    )

    private fun save(name: String, capture: () -> Bitmap) {
        val base = File(System.getProperty("user.dir") ?: ".")
        val dir = File(base.parentFile ?: base, "docs/screenshots")
        dir.mkdirs()
        val bmp = capture()
        FileOutputStream(File(dir, name)).use { out -> bmp.compress(Bitmap.CompressFormat.PNG, 100, out) }
    }

    private fun render(mode: ThemeMode, name: String) {
        rule.setContent {
            YuySshTheme(themeMode = mode) {
                Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    HostsContent(state = state())
                }
            }
        }
        rule.waitForIdle()
        save(name) { rule.onRoot().captureToImage().asAndroidBitmap() }
    }

    @Test fun hosts_dark() = render(ThemeMode.DARK, "hosts-dark.png")
    @Test fun hosts_light() = render(ThemeMode.LIGHT, "hosts-light.png")
}
