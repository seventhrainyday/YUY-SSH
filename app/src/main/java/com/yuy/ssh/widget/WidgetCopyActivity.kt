package com.yuy.ssh.widget

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.os.Bundle
import android.widget.Toast

/**
 * 6D：桌面小部件的「片段」点击入口。
 * Android 10+ 只有前台（或有输入焦点）的应用才能写剪贴板，BroadcastReceiver 里会被拒绝，
 * 所以用一个无界面透明 Activity 承接：复制命令到剪贴板 → Toast 提示 → 立刻结束。
 */
class WidgetCopyActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val cmd = intent.getStringExtra(EXTRA_COMMAND)
        val title = intent.getStringExtra(EXTRA_TITLE).orEmpty()
        if (!cmd.isNullOrEmpty()) {
            runCatching {
                val cm = getSystemService(CLIPBOARD_SERVICE) as ClipboardManager
                cm.setPrimaryClip(ClipData.newPlainText("snippet", cmd))
                Toast.makeText(this, "已复制片段${if (title.isNotBlank()) "：$title" else ""}", Toast.LENGTH_SHORT).show()
            }.onFailure {
                Toast.makeText(this, "复制失败", Toast.LENGTH_SHORT).show()
            }
        }
        finish()
        overridePendingTransition(0, 0)
    }

    companion object {
        const val EXTRA_COMMAND = "com.yuy.ssh.widget.extra.COMMAND"
        const val EXTRA_TITLE = "com.yuy.ssh.widget.extra.TITLE"
    }
}
