package com.yuy.ssh.ui.connections

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.yuy.ssh.data.entity.AuthType
import com.yuy.ssh.data.entity.ProxyType
import com.yuy.ssh.ssh.KeyGen
import com.yuy.ssh.ssh.TestStep
import com.yuy.ssh.ssh.TestReport

private val TAB_TITLES = listOf("基本", "认证", "高级")

@Composable
fun ConnectionEditScreen(
    onDone: () -> Unit,
    onOpenForwards: (Long) -> Unit = {},
    viewModel: ConnectionEditViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val testing by viewModel.testing.collectAsStateWithLifecycle()
    val report by viewModel.testReport.collectAsStateWithLifecycle()
    var showProxyDialog by remember { mutableStateOf(false) }
    var tab by remember { mutableStateOf(0) }

    LaunchedEffect(state.saved, state.deleted) {
        if (state.saved || state.deleted) onDone()
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 4.dp, end = 8.dp, top = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onDone) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
            }
            Text(
                text = if (state.isEditing) "编辑连接" else "新建连接",
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.weight(1f),
            )
            if (state.isEditing) {
                TextButton(onClick = { viewModel.delete() }) {
                    Text("删除", color = MaterialTheme.colorScheme.error)
                }
            }
            TextButton(onClick = { viewModel.save() }) { Text("保存") }
        }

        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            TAB_TITLES.forEachIndexed { i, title ->
                FilterChip(selected = tab == i, onClick = { tab = i }, label = { Text(title) })
            }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            state.error?.let {
                Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
            }

            when (tab) {
                0 -> BasicTab(state, viewModel, testing, report)
                1 -> AuthTab(state, viewModel)
                else -> AdvancedTab(state, viewModel, onOpenForwards, onNewProxy = { showProxyDialog = true })
            }

            Spacer(Modifier.height(24.dp))
        }
    }

    if (state.generatedPublicKey != null) {
        PublicKeyDialog(
            publicKey = state.generatedPublicKey ?: "",
            onDismiss = viewModel::dismissGeneratedKey,
        )
    }
    if (showProxyDialog) {
        ProxyDialog(
            onDismiss = { showProxyDialog = false },
            onCreate = { n, t, h, p, u, pw ->
                viewModel.addProxy(n, t, h, p, u, pw)
                showProxyDialog = false
            },
        )
    }
}

@Composable
private fun BasicTab(
    state: ConnectionEditUiState,
    viewModel: ConnectionEditViewModel,
    testing: Boolean,
    report: TestReport?,
) {
    TestConnectionPanel(
        testing = testing,
        report = report,
        onTest = viewModel::testConnection,
        onClear = viewModel::clearTestReport,
    )
    Field("名称", state.name) { v -> viewModel.update { it.copy(name = v) } }
    Field("主机 (IPv4 / IPv6 / 域名)", state.host) { v -> viewModel.update { it.copy(host = v) } }
    Field("端口", state.port) { v -> viewModel.update { it.copy(port = v.filter(Char::isDigit)) } }
    Field("用户名", state.username) { v -> viewModel.update { it.copy(username = v) } }

    SectionLabel("分组与标签")
    Field("分组", state.groupName) { v -> viewModel.update { it.copy(groupName = v) } }
    Field("标签（逗号分隔）", state.tagNames) { v -> viewModel.update { it.copy(tagNames = v) } }

    Row(
        modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("收藏", modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
        Switch(
            checked = state.isFavorite,
            onCheckedChange = { v -> viewModel.update { it.copy(isFavorite = v) } },
        )
    }
}

@Composable
private fun AuthTab(state: ConnectionEditUiState, viewModel: ConnectionEditViewModel) {
    SectionLabel("身份（认证中心，优先）")
    if (state.authIdentities.isEmpty()) {
        Text("还没有身份：到 工具 → 认证中心 新建（名称 + 用户名 + 认证方式）。",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    } else {
        androidx.compose.foundation.layout.FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            FilterChip(selected = state.authIdentityId == null, onClick = { viewModel.update { it.copy(authIdentityId = null) } },
                label = { Text("不用身份") })
            state.authIdentities.forEach { idt ->
                FilterChip(selected = state.authIdentityId == idt.id,
                    onClick = { viewModel.update { it.copy(authIdentityId = idt.id) } },
                    label = { Text(idt.name) })
            }
        }
    }
    val picked = state.authIdentities.firstOrNull { it.id == state.authIdentityId }
    if (picked != null) {
        Text("将使用身份「${picked.name}」：用户名 ${picked.username.ifBlank { "—" }}；下面的单机认证字段会被忽略。",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
    }
    SectionLabel("或：单机认证（兼容旧方式）")
    AuthTypeRow(state.authType) { v -> viewModel.update { it.copy(authType = v) } }
    SecretField(state) { v -> viewModel.update { it.copy(secret = v) } }
    if (state.authType == AuthType.PRIVATE_KEY) {
        KeyGenRow(onGenerate = viewModel::generateKey)
    }
}

@Composable
private fun AdvancedTab(
    state: ConnectionEditUiState,
    viewModel: ConnectionEditViewModel,
    onOpenForwards: (Long) -> Unit,
    onNewProxy: () -> Unit,
) {
    if (state.isEditing) {
        OutlinedButton(onClick = { onOpenForwards(state.id) }, modifier = Modifier.fillMaxWidth()) {
            Text("端口转发规则")
        }
    }

    SectionLabel("代理")
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        ProxyDropdown(state) { id -> viewModel.update { it.copy(proxyId = id) } }
        OutlinedButton(onClick = onNewProxy) { Text("新建代理") }
    }

    if (state.otherConnections.isNotEmpty()) {
        SectionLabel("跳板机（按勾选顺序形成 ProxyJump 链）")
        state.otherConnections.forEach { cw ->
            val checked = cw.connection.id in state.jumpIds
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(
                    checked = checked,
                    onCheckedChange = { viewModel.toggleJump(cw.connection.id) },
                )
                Text(
                    text = "${cw.connection.name}  (${cw.connection.username}@${cw.connection.host})",
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
    }

    SectionLabel("SSH Agent 转发（ForwardAgent）")
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.weight(1f)) {
            Text("把本机密钥转发给远端", style = MaterialTheme.typography.bodyLarge)
            Text(
                "开启后，远端上的 ssh / git 等可直接用本机已加载的密钥登录其它主机（仅密钥/证书认证有效）。" +
                    "注意：远端的 root 可借用该密钥签名，只在可信服务器上开启。",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(
            checked = state.agentForwarding,
            onCheckedChange = { v -> viewModel.update { it.copy(agentForwarding = v) } },
        )
    }

    SectionLabel("登录后自动执行命令")
    Field("可选，登录后发送", state.postLoginCommand) { v ->
        viewModel.update { it.copy(postLoginCommand = v) }
    }

    SectionLabel("备注与到期")
    Field("商家 / 平台", state.vendor) { v -> viewModel.update { it.copy(vendor = v) } }
    Field("地区", state.region) { v -> viewModel.update { it.copy(region = v) } }
    Field("到期日 (yyyy-MM-dd)", state.expireDate) { v -> viewModel.update { it.copy(expireDate = v) } }
    Field("备注", state.notes) { v -> viewModel.update { it.copy(notes = v) } }

    SectionLabel("登录后自动执行片段")
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.weight(1f)) {
            Text("启用「登录后自动执行」的片段", style = MaterialTheme.typography.bodyLarge)
            Text(
                "顺序：先发「登录后命令」，再按片段顺序自动发送（跳过含 {{变量}} 或危险命令的片段）",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(
            checked = state.autoRunSnippets,
            onCheckedChange = { v -> viewModel.update { it.copy(autoRunSnippets = v) } },
        )
    }
}

@Composable
private fun TestConnectionPanel(
    testing: Boolean,
    report: TestReport?,
    onTest: () -> Unit,
    onClear: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            FilledTonalButton(onClick = onTest, enabled = !testing) {
                Text(if (testing) "测试中…" else "测试连接")
            }
            if (report != null && !testing) {
                TextButton(onClick = onClear) { Text("清除") }
            }
        }
        if (report != null || testing) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                TestStep.entries.forEach { step ->
                    val r = report?.step(step)
                    val mark = when {
                        r == null -> "○"
                        r.ok -> "✓"
                        else -> "✗"
                    }
                    val color = when {
                        r == null -> MaterialTheme.colorScheme.onSurfaceVariant
                        r.ok -> MaterialTheme.colorScheme.primary
                        else -> MaterialTheme.colorScheme.error
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(mark, color = color, modifier = Modifier.size(18.dp), style = MaterialTheme.typography.bodyMedium)
                        Text(
                            stepLabel(step),
                            modifier = Modifier.padding(start = 6.dp),
                            style = MaterialTheme.typography.labelLarge,
                            color = color,
                        )
                        r?.detail?.takeIf { it.isNotBlank() }?.let {
                            Text(
                                "  $it",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun stepLabel(step: TestStep): String = when (step) {
    TestStep.DNS -> "DNS 解析"
    TestStep.TCP -> "TCP 连通"
    TestStep.HANDSHAKE -> "SSH 握手"
    TestStep.HOSTKEY -> "主机指纹"
    TestStep.AUTH -> "认证"
}

@Composable
private fun KeyGenRow(onGenerate: (KeyGen.KeyType) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(onClick = { onGenerate(KeyGen.KeyType.ED25519) }) { Text("生成 Ed25519") }
        OutlinedButton(onClick = { onGenerate(KeyGen.KeyType.RSA) }) { Text("RSA") }
        OutlinedButton(onClick = { onGenerate(KeyGen.KeyType.ECDSA) }) { Text("ECDSA") }
    }
}

@Composable
private fun PublicKeyDialog(publicKey: String, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("公钥（复制到服务器 authorized_keys）") },
        text = {
            Text(
                text = publicKey,
                fontFamily = FontFamily.Monospace,
                style = MaterialTheme.typography.bodySmall,
            )
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("关闭") } },
    )
}

@Composable
private fun ProxyDialog(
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
                OutlinedTextField(
                    value = name, onValueChange = { name = it },
                    label = { Text("名称") }, singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = type == ProxyType.SOCKS5,
                        onClick = { type = ProxyType.SOCKS5 },
                        label = { Text("SOCKS5") },
                    )
                    FilterChip(
                        selected = type == ProxyType.HTTP,
                        onClick = { type = ProxyType.HTTP },
                        label = { Text("HTTP") },
                    )
                }
                OutlinedTextField(
                    value = host, onValueChange = { host = it },
                    label = { Text("主机") }, singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = port, onValueChange = { port = it.filter(Char::isDigit) },
                    label = { Text("端口") }, singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = username, onValueChange = { username = it },
                    label = { Text("用户名（可选）") }, singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = password, onValueChange = { password = it },
                    label = { Text("密码（可选）") }, singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val defaultPort = if (type == ProxyType.SOCKS5) 1080 else 8080
                onCreate(name, type, host, port.toIntOrNull() ?: defaultPort, username, password)
            }) { Text("创建") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
    )
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(top = 8.dp),
    )
}

@Composable
private fun Field(label: String, value: String, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun AuthTypeRow(selected: AuthType, onSelect: (AuthType) -> Unit) {
    val labels = mapOf(
        AuthType.PASSWORD to "密码",
        AuthType.PRIVATE_KEY to "私钥",
        AuthType.KEYBOARD_INTERACTIVE to "交互",
        AuthType.NONE to "无",
    )
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        AuthType.entries.forEach { type ->
            FilterChip(
                selected = selected == type,
                onClick = { onSelect(type) },
                label = { Text(labels.getValue(type)) },
            )
        }
    }
}

@Composable
private fun SecretField(state: ConnectionEditUiState, onChange: (String) -> Unit) {
    var show by remember { mutableStateOf(false) }
    val label = when (state.authType) {
        AuthType.PASSWORD -> "密码"
        AuthType.PRIVATE_KEY -> "私钥内容 (PEM)"
        AuthType.KEYBOARD_INTERACTIVE -> "交互密码"
        AuthType.NONE -> "凭据（无）"
    }
    OutlinedTextField(
        value = state.secret,
        onValueChange = onChange,
        label = { Text(label) },
        singleLine = state.authType != AuthType.PRIVATE_KEY,
        visualTransformation = if (show) VisualTransformation.None else PasswordVisualTransformation(),
        trailingIcon = {
            IconButton(onClick = { show = !show }) {
                Icon(
                    imageVector = if (show) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                    contentDescription = if (show) "隐藏" else "显示",
                )
            }
        },
        supportingText = {
            if (state.hasExistingSecret && state.secret.isEmpty()) {
                Text("已保存（留空则保持不变）")
            }
        },
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun ProxyDropdown(state: ConnectionEditUiState, onSelect: (Long?) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    val selected = state.proxies.firstOrNull { it.id == state.proxyId }
    Box {
        OutlinedButton(onClick = { expanded = true }) {
            Text("代理：" + (selected?.name ?: "无"))
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            DropdownMenuItem(
                text = { Text("无") },
                onClick = {
                    onSelect(null)
                    expanded = false
                },
            )
            state.proxies.forEach { p ->
                DropdownMenuItem(
                    text = { Text("${p.name} · ${p.type} ${p.host}:${p.port}") },
                    onClick = {
                        onSelect(p.id)
                        expanded = false
                    },
                )
            }
        }
    }
}
