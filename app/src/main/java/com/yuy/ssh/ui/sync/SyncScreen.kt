package com.yuy.ssh.ui.sync

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.yuy.ssh.sync.ConflictCopy
import com.yuy.ssh.sync.SyncConflict
import com.yuy.ssh.sync.SyncManager
import com.yuy.ssh.sync.SyncOutcome
import com.yuy.ssh.sync.SyncState
import com.yuy.ssh.sync.SyncStatus
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.inject.Inject

data class SyncUiState(
    val url: String = "",
    val username: String = "",
    val hasRemotePass: Boolean = false,
    val hasSyncPass: Boolean = false,
    val auto: Boolean = true,
    val status: SyncStatus = SyncStatus(),
    val conflicts: List<SyncConflict>? = null,
    val copies: List<ConflictCopy> = emptyList(),
    val note: String? = null,
)

@HiltViewModel
class SyncViewModel @Inject constructor(private val sync: SyncManager) : ViewModel() {
    private val _state = MutableStateFlow(
        SyncUiState(
            url = sync.url,
            username = sync.username,
            hasRemotePass = sync.hasRemotePassword,
            hasSyncPass = sync.hasSyncPassword,
            auto = sync.autoSync,
            status = sync.status.value,
            copies = sync.listConflictCopies(),
        )
    )
    val state = _state.asStateFlow()

    init {
        viewModelScope.launch {
            sync.status.collect { st ->
                _state.update {
                    it.copy(
                        status = st,
                        url = if (sync.url.isNotBlank()) sync.url else it.url,
                        username = if (sync.username.isNotBlank()) sync.username else it.username,
                        hasRemotePass = sync.hasRemotePassword,
                        hasSyncPass = sync.hasSyncPassword,
                    )
                }
            }
        }
    }

    fun saveConfig(url: String, user: String, password: String, syncPass: String) {
        viewModelScope.launch {
            sync.configure(url, user, password, syncPass)
            _state.update {
                it.copy(
                    url = sync.url, username = sync.username,
                    hasRemotePass = sync.hasRemotePassword, hasSyncPass = sync.hasSyncPassword,
                    note = "已保存配置",
                )
            }
            runSync()
        }
    }

    fun setAuto(enabled: Boolean) {
        sync.setAuto(enabled)
        _state.update { it.copy(auto = enabled) }
    }

    fun runSync() {
        if (_state.value.status.state == SyncState.SYNCING) return
        viewModelScope.launch {
            val outcome = sync.sync()
            _state.update {
                it.copy(
                    conflicts = (outcome as? SyncOutcome.Conflict)?.conflicts,
                    copies = sync.listConflictCopies(),
                    note = when (outcome) {
                        is SyncOutcome.Conflict -> null
                        is SyncOutcome.Error -> null
                        else -> sync.status.value.message
                    },
                )
            }
        }
    }

    fun resolve(mode: String) {
        val c = _state.value.conflicts ?: return
        _state.update { it.copy(conflicts = null) }
        viewModelScope.launch {
            when (mode) {
                "local" -> sync.resolveLocalWins()
                "remote" -> sync.resolveRemoteWins()
                else -> sync.resolveKeepBoth()
            }
            _state.update {
                it.copy(copies = sync.listConflictCopies(), note = sync.status.value.message, conflicts = null)
            }
            // 解决后再同步一次，确认两边一致（冲突已消失）
            if (mode == "local" || mode == "remote") {
                val again = sync.sync()
                if (again is SyncOutcome.Conflict) _state.update { it.copy(conflicts = again.conflicts) }
            }
        }
    }

    fun restoreCopy(name: String) {
        viewModelScope.launch {
            val ok = sync.restoreConflictCopy(name)
            _state.update {
                it.copy(
                    copies = sync.listConflictCopies(),
                    note = if (ok) "已恢复 $name（下次同步将上传）" else "恢复失败（同步密码不匹配或文件损坏）",
                )
            }
        }
    }

    fun clearNote() = _state.update { it.copy(note = null) }
}

private val TS = SimpleDateFormat("MM-dd HH:mm", Locale.getDefault())

fun syncStateText(st: SyncStatus): String = when (st.state) {
    SyncState.IDLE -> if (st.configured) "未同步" else "未配置"
    SyncState.SYNCING -> "同步中…"
    SyncState.OK -> if (st.pending) "已同步 · 有改动待上传" else "已同步"
    SyncState.OFFLINE -> "离线 · 待补同步"
    SyncState.CONFLICT -> "冲突待处理（${st.conflictCount} 项）"
    SyncState.ERROR -> "同步失败"
}

@Composable
fun SyncScreen(onBack: () -> Unit, viewModel: SyncViewModel = hiltViewModel()) {
    val s by viewModel.state.collectAsStateWithLifecycle()
    var url by remember(s.url) { mutableStateOf(s.url) }
    var user by remember(s.username) { mutableStateOf(s.username) }
    var password by remember { mutableStateOf("") }
    var syncPass by remember { mutableStateOf("") }
    var restoreFor by remember { mutableStateOf<String?>(null) }
    val busy = s.status.state == SyncState.SYNCING

    Column(Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 4.dp, end = 12.dp, top = 8.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回") }
            Text("同步（WebDAV）", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
        }
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                "整份配置（主机 / 身份 / 密钥 / 证书 / 密码 / 片段 / 代理 / 设置）用「同步密码」端到端加密后上传；" +
                    "服务器上只有密文，没有同步密码谁也解不开。",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            // ---- 状态卡 ----
            com.yuy.ssh.ui.glass.GlassCard(modifier = Modifier.fillMaxWidth().padding(top = 6.dp)) {
                Column(Modifier.fillMaxWidth().padding(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("同步状态", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                        Text(
                            syncStateText(s.status),
                            style = MaterialTheme.typography.labelLarge,
                            color = when (s.status.state) {
                                SyncState.CONFLICT, SyncState.ERROR -> MaterialTheme.colorScheme.error
                                SyncState.OFFLINE -> MaterialTheme.colorScheme.tertiary
                                SyncState.OK -> MaterialTheme.colorScheme.primary
                                else -> MaterialTheme.colorScheme.onSurfaceVariant
                            },
                        )
                    }
                    if (s.status.lastSyncAt > 0) {
                        Text("上次同步：${TS.format(Date(s.status.lastSyncAt))}", style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if (s.status.message.isNotBlank()) {
                        Text(s.status.message, style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    val note = s.note
                    if (note != null) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.weight(1f))
                            TextButton(onClick = viewModel::clearNote) { Text("知道了") }
                        }
                    }
                    Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { viewModel.runSync() }, enabled = !busy && s.status.configured) {
                            Text(if (busy) "同步中…" else "立即同步")
                        }
                        if (s.status.state == SyncState.CONFLICT) {
                            OutlinedButton(onClick = { viewModel.runSync() }, enabled = !busy) { Text("处理冲突") }
                        }
                    }
                }
            }

            // ---- 配置 ----
            OutlinedTextField(
                value = url, onValueChange = { url = it }, label = { Text("WebDAV 文件 URL") },
                placeholder = { Text("https://dav.example.com/yuy-ssh/yuy-ssh-sync.enc") },
                supportingText = { Text("以 / 结尾会自动补文件名 " + SyncManager.DEFAULT_FILE) },
                modifier = Modifier.fillMaxWidth(), singleLine = true,
            )
            OutlinedTextField(
                value = user, onValueChange = { user = it }, label = { Text("WebDAV 用户名（可选）") },
                modifier = Modifier.fillMaxWidth(), singleLine = true,
            )
            OutlinedTextField(
                value = password, onValueChange = { password = it },
                label = { Text(if (s.hasRemotePass) "WebDAV 密码（已保存，留空=不改）" else "WebDAV 密码") },
                modifier = Modifier.fillMaxWidth(), singleLine = true,
            )
            OutlinedTextField(
                value = syncPass, onValueChange = { syncPass = it },
                label = { Text(if (s.hasSyncPass) "同步密码（已保存，留空=不改）" else "同步密码（端到端加密）") },
                supportingText = { Text("两台设备必须填同一个同步密码；忘了无法解密服务器上的备份") },
                modifier = Modifier.fillMaxWidth(), singleLine = true,
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("自动同步", style = MaterialTheme.typography.bodyMedium)
                    Text("启动时 / 改动后防抖 4.5 秒 / 联网恢复时自动同步；离线不打扰，下次补上",
                        style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Switch(checked = s.auto, onCheckedChange = { viewModel.setAuto(it) })
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { viewModel.saveConfig(url, user, password, syncPass); password = ""; syncPass = "" }, enabled = !busy) {
                    Text("保存并同步")
                }
            }

            // ---- 冲突副本 ----
            if (s.copies.isNotEmpty()) {
                Text("本地冲突副本（${s.copies.size}）", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 10.dp))
                Text("冲突时选「保留两份」存下的本地快照（加密，用同步密码才能恢复）。恢复会用副本覆盖本机数据，下次同步上传。",
                    style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                s.copies.forEach { c ->
                    com.yuy.ssh.ui.glass.GlassCard(modifier = Modifier.fillMaxWidth()) {
                        Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(c.name, style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace)
                                Text("${TS.format(Date(c.savedAt))} · ${c.sizeBytes / 1024} KB", style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            TextButton(onClick = { restoreFor = c.name }) { Text("恢复") }
                        }
                    }
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }

    val conflicts = s.conflicts
    if (conflicts != null) {
        AlertDialog(
            onDismissRequest = { /* 必须选择，不静默关闭 */ },
            title = { Text("同步冲突（${conflicts.size} 项）") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    Text("本地和服务器都改了同一项，没有自动覆盖。请选择：", style = MaterialTheme.typography.bodySmall)
                    Spacer(Modifier.height(6.dp))
                    conflicts.take(8).forEach { c ->
                        Text("· ${c.label()}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                    }
                    if (conflicts.size > 8) Text("… 还有 ${conflicts.size - 8} 项", style = MaterialTheme.typography.labelSmall)
                    Spacer(Modifier.height(8.dp))
                    Text("用本地覆盖远程：服务器改成这台设备的数据。\n用远程覆盖本地：这台设备改成服务器的数据。\n保留两份：本地快照另存为加密副本，再采用远程版本（之后可在同步页恢复副本）。",
                        style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            },
            confirmButton = { TextButton(onClick = { viewModel.resolve("local") }) { Text("用本地覆盖远程") } },
            dismissButton = {
                Row {
                    TextButton(onClick = { viewModel.resolve("remote") }) { Text("用远程覆盖本地") }
                    TextButton(onClick = { viewModel.resolve("keep") }) { Text("保留两份") }
                }
            },
        )
    }

    restoreFor?.let { name ->
        AlertDialog(
            onDismissRequest = { restoreFor = null },
            title = { Text("恢复本地冲突副本？") },
            text = { Text("会用副本「$name」覆盖本机的主机/身份/密钥等数据，并在下次同步时上传覆盖服务器。确定恢复？") },
            confirmButton = {
                TextButton(onClick = { viewModel.restoreCopy(name); restoreFor = null }) { Text("恢复") }
            },
            dismissButton = { TextButton(onClick = { restoreFor = null }) { Text("取消") } },
        )
    }
}
