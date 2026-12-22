package com.yuy.ssh.ui.forwards

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.yuy.ssh.data.entity.ForwardType
import com.yuy.ssh.data.entity.PortForwardEntity

@Composable
fun PortForwardsScreen(
    onBack: () -> Unit,
    viewModel: PortForwardsViewModel = hiltViewModel(),
) {
    val forwards by viewModel.forwards.collectAsStateWithLifecycle()
    val states by viewModel.states.collectAsStateWithLifecycle()
    val ctx = LocalContext.current
    var dialogVisible by remember { mutableStateOf(false) }
    var dialogTarget by remember { mutableStateOf<PortForwardEntity?>(null) }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(start = 4.dp, end = 12.dp, top = 8.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                }
                Text("端口转发", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(start = 4.dp))
            }
            Text(
                "转发绑定到该连接的一个已连接终端会话（同一主机的多个会话共用）",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 20.dp, end = 20.dp, bottom = 4.dp),
            )

            if (forwards.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
                    Text(
                        "还没有转发规则。点右下角 + 新建；开启「随连接自动启动」后，连上该连接即生效。",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(
                        start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp,
                    ),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(forwards, key = { it.id }) { f ->
                        Card(
                            onClick = { dialogTarget = f; dialogVisible = true },
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                        ) {
                            Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
                                Text(forwardSummary(f), style = MaterialTheme.typography.bodyMedium)
                                Text(
                                    text = if (f.autoStart) "随连接自动启动" else "手动（未自动启动）",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (f.autoStart) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                val st = states[f.id]
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    val text = when {
                                        st?.running == true -> "运行中" + (st.actualPort?.let { " :$it" } ?: "")
                                        st?.error != null -> "失败：${st.error}"
                                        else -> "已停止"
                                    }
                                    val color = when {
                                        st?.running == true -> MaterialTheme.colorScheme.primary
                                        st?.error != null -> MaterialTheme.colorScheme.error
                                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                                    }
                                    Text(text, style = MaterialTheme.typography.labelSmall, color = color, modifier = Modifier.weight(1f))
                                    if (f.type == ForwardType.LOCAL && st?.running == true) {
                                        TextButton(onClick = { openBrowser(ctx, st.actualPort ?: f.bindPort) }) { Text("浏览器打开") }
                                    }
                                    TextButton(onClick = { viewModel.toggle(f) }) { Text(if (st?.running == true) "停止" else "启动") }
                                }
                            }
                        }
                    }
                }
            }
        }

        FloatingActionButton(
            onClick = { dialogTarget = null; dialogVisible = true },
            modifier = Modifier.align(Alignment.BottomEnd).padding(20.dp),
        ) {
            Icon(Icons.Filled.Add, contentDescription = "新建转发规则")
        }
    }

    if (dialogVisible) {
        PortForwardDialog(
            initial = dialogTarget,
            onDismiss = { dialogVisible = false },
            onSave = { forward ->
                viewModel.save(forward)
                dialogVisible = false
            },
            onDelete = { forward ->
                viewModel.delete(forward)
                dialogVisible = false
            },
            makeNew = viewModel::newEntity,
        )
    }
}

private fun forwardSummary(f: PortForwardEntity): String = when (f.type) {
    ForwardType.LOCAL -> "本地  ${f.bindHost}:${f.bindPort}  →  ${f.destHost}:${f.destPort}"
    ForwardType.REMOTE -> "远程  ${f.bindHost}:${f.bindPort}  →  ${f.destHost}:${f.destPort}"
    ForwardType.DYNAMIC -> "动态 SOCKS5  ${f.bindHost}:${f.bindPort}"
}

@Composable
private fun PortForwardDialog(
    initial: PortForwardEntity?,
    onDismiss: () -> Unit,
    onSave: (PortForwardEntity) -> Unit,
    onDelete: (PortForwardEntity) -> Unit,
    makeNew: () -> PortForwardEntity,
) {
    val base = initial ?: makeNew()
    var type by remember { mutableStateOf(base.type) }
    var bindHost by remember { mutableStateOf(base.bindHost) }
    var bindPort by remember { mutableStateOf(if (base.bindPort > 0) base.bindPort.toString() else "") }
    var destHost by remember { mutableStateOf(base.destHost) }
    var destPort by remember { mutableStateOf(if (base.destPort > 0) base.destPort.toString() else "") }
    var autoStart by remember { mutableStateOf(base.autoStart) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "新建转发规则" else "编辑转发规则") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = type == ForwardType.LOCAL, onClick = { type = ForwardType.LOCAL }, label = { Text("本地") })
                    FilterChip(selected = type == ForwardType.REMOTE, onClick = { type = ForwardType.REMOTE }, label = { Text("远程") })
                    FilterChip(selected = type == ForwardType.DYNAMIC, onClick = { type = ForwardType.DYNAMIC }, label = { Text("动态") })
                }
                OutlinedTextField(
                    value = bindHost, onValueChange = { bindHost = it },
                    label = { Text(if (type == ForwardType.REMOTE) "服务器监听地址" else "本地监听地址") },
                    singleLine = true, modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = bindPort, onValueChange = { bindPort = it.filter(Char::isDigit) },
                    label = { Text("监听端口") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                )
                if (type != ForwardType.DYNAMIC) {
                    OutlinedTextField(
                        value = destHost, onValueChange = { destHost = it },
                        label = { Text("目标主机") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = destPort, onValueChange = { destPort = it.filter(Char::isDigit) },
                        label = { Text("目标端口") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("随连接自动启动", modifier = Modifier.weight(1f))
                    Switch(checked = autoStart, onCheckedChange = { autoStart = it })
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val bp = bindPort.toIntOrNull() ?: 0
                if (bp in 1..65535) {
                    onSave(
                        base.copy(
                            type = type,
                            bindHost = bindHost.trim().ifEmpty { "127.0.0.1" },
                            bindPort = bp,
                            destHost = if (type == ForwardType.DYNAMIC) "" else destHost.trim(),
                            destPort = if (type == ForwardType.DYNAMIC) 0 else (destPort.toIntOrNull() ?: 0),
                            autoStart = autoStart,
                        )
                    )
                }
            }) { Text("保存") }
        },
        dismissButton = {
            Row {
                if (initial != null) {
                    TextButton(onClick = { onDelete(initial) }) {
                        Text("删除", color = MaterialTheme.colorScheme.error)
                    }
                }
                TextButton(onClick = onDismiss) { Text("取消") }
            }
        },
    )
}

private fun openBrowser(ctx: android.content.Context, port: Int) {
    runCatching {
        val uri = android.net.Uri.parse("http://127.0.0.1:$port")
        ctx.startActivity(
            android.content.Intent(android.content.Intent.ACTION_VIEW, uri)
                .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }
}
