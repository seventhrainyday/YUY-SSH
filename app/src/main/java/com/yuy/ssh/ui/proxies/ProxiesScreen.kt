package com.yuy.ssh.ui.proxies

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
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.yuy.ssh.data.crypto.SecretsStore
import com.yuy.ssh.data.dao.ProxyDao
import com.yuy.ssh.data.entity.ProxyEntity
import com.yuy.ssh.data.entity.ProxyType
import com.yuy.ssh.ssh.HostProbe
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class ProxyCheck(val ok: Boolean, val ms: Long? = null)

@HiltViewModel
class ProxiesViewModel @Inject constructor(
    private val dao: ProxyDao,
    private val secretsStore: SecretsStore,
) : ViewModel() {

    val proxies: StateFlow<List<ProxyEntity>> =
        dao.observeAll().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _checks = MutableStateFlow<Map<Long, ProxyCheck>>(emptyMap())
    val checks: StateFlow<Map<Long, ProxyCheck>> = _checks.asStateFlow()

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()
    fun clearMessage() { _message.value = null }

    fun add(name: String, type: ProxyType, host: String, port: Int, username: String, password: String) {
        if (name.isBlank() || host.isBlank()) {
            _message.value = "名称和主机不能为空"
            return
        }
        viewModelScope.launch {
            val alias = if (password.isNotEmpty()) {
                secretsStore.newAlias().also { secretsStore.put(it, password) }
            } else null
            dao.insert(
                ProxyEntity(
                    name = name.trim(),
                    type = type,
                    host = host.trim(),
                    port = port,
                    username = username.trim(),
                    passwordAlias = alias,
                )
            )
            _message.value = "已添加代理"
        }
    }

    fun delete(p: ProxyEntity) = viewModelScope.launch {
        p.passwordAlias?.let { runCatching { secretsStore.delete(it) } }
        dao.delete(p)
        _checks.update { it - p.id }
    }

    fun test(p: ProxyEntity) = viewModelScope.launch {
        val ms = HostProbe.probe(p.host, p.port)
        _checks.update { it + (p.id to ProxyCheck(ok = ms != null, ms = ms)) }
    }
}

@Composable
fun ProxiesScreen(
    onBack: () -> Unit,
    viewModel: ProxiesViewModel = hiltViewModel(),
) {
    val proxies by viewModel.proxies.collectAsStateWithLifecycle()
    val checks by viewModel.checks.collectAsStateWithLifecycle()
    val message by viewModel.message.collectAsStateWithLifecycle()
    var showAdd by remember { mutableStateOf(false) }
    var pendingDelete by remember { mutableStateOf<ProxyEntity?>(null) }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(start = 4.dp, end = 12.dp, top = 8.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回") }
                Text("代理", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                Text("${proxies.size}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }

            message?.let {
                Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary, modifier = Modifier.weight(1f))
                    TextButton(onClick = viewModel::clearMessage) { Text("知道了") }
                }
            }

            if (proxies.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("还没有代理。点右下角 + 新建。", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            } else {
                LazyColumn(modifier = Modifier.fillMaxSize(), contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 96.dp)) {
                    items(proxies, key = { it.id }) { p ->
                        val chk = checks[p.id]
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(start = 20.dp, top = 10.dp, bottom = 10.dp, end = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("${p.name} · ${p.type}", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    "${p.host}:${p.port}" + (if (p.username.isNotBlank()) " · ${p.username}" else ""),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                when {
                                    chk == null -> {}
                                    chk.ok -> Text("连通 · ${chk.ms}ms", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                                    else -> Text("不可达", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error)
                                }
                            }
                            TextButton(onClick = { viewModel.test(p) }) { Text("测试") }
                            IconButton(onClick = { pendingDelete = p }) { Icon(Icons.Filled.Delete, contentDescription = "删除") }
                        }
                    }
                }
            }
        }

        FloatingActionButton(
            onClick = { showAdd = true },
            modifier = Modifier.align(Alignment.BottomEnd).padding(20.dp),
        ) { Icon(Icons.Filled.Add, contentDescription = "新建代理") }
    }

    if (showAdd) {
        AddProxyDialog(
            onDismiss = { showAdd = false },
            onCreate = { n, t, h, port, u, pw ->
                viewModel.add(n, t, h, port, u, pw)
                showAdd = false
            },
        )
    }
    pendingDelete?.let { p ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("删除代理") },
            text = { Text("确定删除代理「${p.name}」？") },
            confirmButton = {
                TextButton(onClick = { viewModel.delete(p); pendingDelete = null }) {
                    Text("删除", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = { pendingDelete = null }) { Text("取消") } },
        )
    }
}

@Composable
private fun AddProxyDialog(
    onDismiss: () -> Unit,
    onCreate: (String, ProxyType, String, Int, String, String) -> Unit,
) {
    var name by remember { mutableStateOf("") }
    var type by remember { mutableStateOf(ProxyType.SOCKS5) }
    var host by remember { mutableStateOf("") }
    var port by remember { mutableStateOf("1080") }
    var username by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("新建代理") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("名称") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = type == ProxyType.SOCKS5, onClick = { type = ProxyType.SOCKS5 }, label = { Text("SOCKS5") })
                    FilterChip(selected = type == ProxyType.HTTP, onClick = { type = ProxyType.HTTP }, label = { Text("HTTP") })
                }
                OutlinedTextField(value = host, onValueChange = { host = it }, label = { Text("主机") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = port, onValueChange = { port = it.filter(Char::isDigit) }, label = { Text("端口") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = username, onValueChange = { username = it }, label = { Text("用户名（可选）") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = password, onValueChange = { password = it }, label = { Text("密码（可选）") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val p = port.toIntOrNull() ?: (if (type == ProxyType.SOCKS5) 1080 else 8080)
                onCreate(name, type, host, p, username, password)
            }) { Text("创建") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
    )
}
