package com.yuy.ssh.widget

import android.Manifest
import android.app.Activity
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
import com.yuy.ssh.data.entity.ConnectionEntity
import com.yuy.ssh.data.repo.ConnectionRepository
import com.yuy.ssh.data.dao.SnippetDao
import com.yuy.ssh.notify.SnippetResultNotifier
import com.yuy.ssh.ssh.ConnectionConfigFactory
import com.yuy.ssh.ssh.HostKeyVerifier
import com.yuy.ssh.ssh.JschEngine
import com.yuy.ssh.ui.snippets.SnippetUtils
import com.yuy.ssh.ui.theme.ThemeMode
import com.yuy.ssh.ui.theme.YuySshTheme
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@EntryPoint
@InstallIn(SingletonComponent::class)
interface WidgetRunEntryPoint {
    fun connectionRepository(): ConnectionRepository
    fun connectionConfigFactory(): ConnectionConfigFactory
    fun snippetDao(): SnippetDao
}

/**
 * 6D.3：桌面小部件「执行」片段 — 先在本 Activity 里选一台主机，再用现有 exec 通道执行命令，
 * 结果（成功/失败 + 输出摘要）发通知。占位符/危险命令不在小部件执行（提示到 App 内）。
 */
class WidgetRunActivity : ComponentActivity() {

    /** Android 13+ 发通知要运行时权限：进页面先请求（拒绝也继续，只是没有结果通知、仍有 Toast）。 */
    private val notifPerm = registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val command = intent.getStringExtra(EXTRA_COMMAND).orEmpty()
        val title = intent.getStringExtra(EXTRA_TITLE).orEmpty().ifBlank { command.take(24) }
        if (command.isBlank()) {
            finish()
            return
        }
        if (Build.VERSION.SDK_INT >= 33 && !SnippetResultNotifier.hasPermission(this)) {
            runCatching { notifPerm.launch(Manifest.permission.POST_NOTIFICATIONS) }
        }
        val ep = EntryPointAccessors.fromApplication(applicationContext, WidgetRunEntryPoint::class.java)
        val blocked = SnippetUtils.placeholders(command).isNotEmpty() || SnippetUtils.isDangerous(command)

        setContent {
            YuySshTheme(themeMode = ThemeMode.DARK) {
                Surface(color = MaterialTheme.colorScheme.surface) {
                    var hosts by remember { mutableStateOf<List<ConnectionEntity>?>(null) }
                    var running by remember { mutableStateOf<String?>(null) }
                    androidx.compose.runtime.LaunchedEffect(Unit) {
                        hosts = runCatching {
                            ep.connectionRepository().observeConnections().first()
                                .map { it.connection }
                                .sortedByDescending { it.lastUsedAt }
                                .take(6)
                        }.getOrDefault(emptyList())
                    }
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text("执行片段：$title", style = MaterialTheme.typography.titleMedium)
                        Text(
                            command,
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 2,
                            modifier = Modifier.padding(top = 4.dp),
                        )
                        Spacer(Modifier.height(10.dp))
                        if (blocked) {
                            Text(
                                "该片段含占位符或危险命令，不能从小部件执行，请在 App 内发送。",
                                color = MaterialTheme.colorScheme.error,
                                style = MaterialTheme.typography.bodySmall,
                            )
                        } else if (running != null) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                CircularProgressIndicator(modifier = Modifier.height(18.dp).padding(end = 8.dp))
                                Text("正在 ${running} 上执行…", style = MaterialTheme.typography.bodySmall)
                            }
                        } else {
                            val list = hosts
                            if (list == null) {
                                Text("加载主机…", style = MaterialTheme.typography.bodySmall)
                            } else if (list.isEmpty()) {
                                Text("还没有主机", style = MaterialTheme.typography.bodySmall)
                            } else {
                                Text("选择要执行的主机", style = MaterialTheme.typography.labelMedium)
                                list.forEach { c ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable(enabled = running == null) {
                                                running = c.name.ifBlank { c.host }
                                                lifecycleScope.launch {
                                                    runAndNotify(ep, c, command, title)
                                                    setResult(Activity.RESULT_OK)
                                                    finish()
                                                }
                                            }
                                            .padding(vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                    ) {
                                        Column(Modifier.fillMaxWidth()) {
                                            Text(c.name.ifBlank { c.host }, style = MaterialTheme.typography.bodyMedium)
                                            Text(
                                                "${c.username}@${c.host}:${c.port}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                            TextButton(onClick = { finish() }) { Text("取消") }
                        }
                    }
                }
            }
        }
    }

    private suspend fun runAndNotify(
        ep: WidgetRunEntryPoint,
        c: ConnectionEntity,
        command: String,
        title: String,
    ) {
        val host = c.name.ifBlank { c.host }
        try {
            val cfg = ep.connectionConfigFactory().build(c)
            val out = withContext(Dispatchers.IO) {
                JschEngine().exec(cfg, HostKeyVerifier { true }, command, timeoutMs = 15_000, maxBytes = 64 * 1024)
            }
            SnippetResultNotifier.notifyResult(applicationContext, title, host, ok = true, output = out)
            Toast.makeText(applicationContext, "片段已执行：$title", Toast.LENGTH_SHORT).show()
        } catch (e: Throwable) {
            val msg = e.message ?: e.javaClass.simpleName
            SnippetResultNotifier.notifyResult(applicationContext, title, host, ok = false, output = msg)
            Toast.makeText(applicationContext, "执行失败：$msg", Toast.LENGTH_SHORT).show()
        }
    }

    companion object {
        const val EXTRA_COMMAND = "com.yuy.ssh.widget.extra.RUN_COMMAND"
        const val EXTRA_TITLE = "com.yuy.ssh.widget.extra.RUN_TITLE"
    }
}
