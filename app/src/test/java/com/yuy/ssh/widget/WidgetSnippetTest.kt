package com.yuy.ssh.widget

import android.app.Application
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import com.yuy.ssh.data.entity.SnippetEntity
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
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
}
