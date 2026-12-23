package com.yuy.ssh.widget

import android.app.Application
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import android.app.NotificationManager
import com.yuy.ssh.data.entity.SnippetEntity
import com.yuy.ssh.notify.SnippetResultNotifier
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** 6D：小部件片段（选取规则 + 点击复制的透明 Activity）。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class WidgetSnippetTest {

    private fun snip(id: Long, title: String, cmd: String, cat: String = "") =
        SnippetEntity(id = id, category = cat, title = title, command = cmd)

    @Test
    fun favorites_first_then_fallback_to_first_items() {
        val all = listOf(snip(1, "a", "uptime"), snip(2, "b", "df -h"), snip(3, "c", "free"), snip(4, "d", "ls"))
        // 无收藏 → 前 3 条
        assertEquals(listOf(1L, 2L, 3L), pickWidgetSnippets(all, emptySet()).map { it.id })
        // 有收藏 → 只放收藏（保持既有顺序），最多 3 条
        assertEquals(listOf(2L, 4L), pickWidgetSnippets(all, setOf(4L, 2L)).map { it.id })
        // 收藏超过 3 条截断
        assertEquals(3, pickWidgetSnippets(all, setOf(1L, 2L, 3L, 4L)).size)
    }

    @Test
    fun widget_copy_activity_puts_command_in_clipboard() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val intent = Intent(app, WidgetCopyActivity::class.java).apply {
            putExtra(WidgetCopyActivity.EXTRA_COMMAND, "uptime")
            putExtra(WidgetCopyActivity.EXTRA_TITLE, "disk-usage")
        }
        val controller = Robolectric.buildActivity(WidgetCopyActivity::class.java, intent).setup()
        val cm = app.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        assertEquals("uptime", cm.primaryClip?.getItemAt(0)?.text?.toString())
        assertEquals(true, controller.get().isFinishing)
    }

    @Test
    fun run_result_notification_contains_title_host_and_output() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        shadowOf(app).grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS)
        SnippetResultNotifier.notifyResult(app, "disk-usage", "prod-1", ok = true, output = "Filesystem /dev/vda1 42%", tag = 7)
        val nm = app.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val posted = shadowOf(nm).allNotifications
        assertEquals(1, posted.size)
        val extras = posted[0].extras
        assertEquals("片段已执行：disk-usage", extras.getString("android.title"))
        assertEquals(true, extras.getString("android.text").orEmpty().contains("prod-1"))
        assertEquals(true, extras.getString("android.text").orEmpty().contains("42%"))
    }

    @Test
    fun run_result_notification_failure_prefix() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        shadowOf(app).grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS)
        SnippetResultNotifier.notifyResult(app, "disk-usage", "prod-1", ok = false, output = "Auth fail", tag = 8)
        val nm = app.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val posted = shadowOf(nm).allNotifications
        assertEquals(1, posted.size)
        assertEquals("片段执行失败：disk-usage", posted[0].extras.getString("android.title"))
    }

    @Test
    fun widget_row_counts_stay_within_glance_column_limit_of_10_children() {
        // 子元素数：标题 + 空行 + hosts + (有片段时 3 个固定元素 + snippets)
        fun children(h: Int, s: Int, hasSnips: Boolean) = 2 + h + (if (hasSnips) 3 + s else 0)
        for (h in listOf(110f, 144f, 180f, 220f, 260f, 300f, 360f)) {
            val (hosts, snips) = widgetRowCounts(h, hasSnippets = true)
            assertTrue("height=$h hosts=$hosts snips=$snips", children(hosts, snips, true) <= 10)
            if (h >= 120f) assertTrue("有片段时至少 1 行片段 height=$h", snips >= 1) else assertEquals(0, snips)
            val (h2, s2) = widgetRowCounts(h, hasSnippets = false)
            assertTrue("no-snippet height=$h", children(h2, s2, false) <= 10)
            assertEquals(0, s2)
        }
        // 300dp 以上给 2 主机 + 3 片段
        assertEquals(2 to 3, widgetRowCounts(300f, true))
        // 144dp 小部件：1 主机 + 1 片段（3x2 默认尺寸）
        assertEquals(1 to 1, widgetRowCounts(144f, true))
    }
}
