package com.pocketssh.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pocketssh.ui.lock.canUseBiometric
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun SettingsScreen(
    modifier: Modifier = Modifier,
    onOpenSnippets: () -> Unit = {},
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val lockEnabled by viewModel.lockEnabled.collectAsStateWithLifecycle()
    val biometricEnabled by viewModel.biometricEnabled.collectAsStateWithLifecycle()
    val hasPin by viewModel.hasPin.collectAsStateWithLifecycle()
    val message by viewModel.message.collectAsStateWithLifecycle()

    val ctx = LocalContext.current
    val activity = ctx as? FragmentActivity
    val biometricAvailable = remember { activity?.let { canUseBiometric(it) } ?: false }
    val scope = rememberCoroutineScope()

    var pinDialog by remember { mutableStateOf(false) }
    var pendingEnable by remember { mutableStateOf(false) }
    var exportDialog by remember { mutableStateOf(false) }
    var sshDialog by remember { mutableStateOf(false) }
    var pendingExportPw by remember { mutableStateOf<String?>(null) }
    var pendingImportPayload by remember { mutableStateOf<String?>(null) }
    var importPassDialog by remember { mutableStateOf(false) }

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/octet-stream"),
    ) { uri ->
        val pw = pendingExportPw
        if (uri != null && pw != null) viewModel.exportToUri(pw, uri)
        pendingExportPw = null
    }
    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val text = withContext(Dispatchers.IO) {
                    ctx.contentResolver.openInputStream(uri)?.use { it.readBytes().toString(Charsets.UTF_8) }
                } ?: ""
                if (text.isNotBlank()) {
                    pendingImportPayload = text
                    importPassDialog = true
                }
            }
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("设置", style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.primary)

        OutlinedButton(onClick = onOpenSnippets, modifier = Modifier.fillMaxWidth()) { Text("命令片段") }

        SectionTitle("应用锁")
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("启用应用锁", modifier = Modifier.weight(1f))
            Switch(
                checked = lockEnabled,
                onCheckedChange = { want ->
                    if (want) {
                        if (hasPin) viewModel.setLockEnabled(true) else {
                            pendingEnable = true
                            pinDialog = true
                        }
                    } else {
                        viewModel.setLockEnabled(false)
                    }
                },
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("指纹解锁", modifier = Modifier.weight(1f))
            Switch(
                checked = biometricEnabled,
                enabled = biometricAvailable,
                onCheckedChange = { viewModel.setBiometricEnabled(it) },
            )
        }
        if (!biometricAvailable) {
            Text(
                "此设备不支持或未录入指纹",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        TextButton(onClick = { pendingEnable = false; pinDialog = true }) {
            Text(if (hasPin) "修改 PIN" else "设置 PIN")
        }

        SectionTitle("备份")
        OutlinedButton(onClick = { exportDialog = true }, modifier = Modifier.fillMaxWidth()) { Text("导出配置（加密）") }
        OutlinedButton(onClick = { importLauncher.launch(arrayOf("*/*")) }, modifier = Modifier.fillMaxWidth()) { Text("导入配置（加密）") }
        OutlinedButton(onClick = { sshDialog = true }, modifier = Modifier.fillMaxWidth()) { Text("导入 ssh_config") }

        message?.let {
            Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
        }
    }

    if (pinDialog) {
        PinSetDialog(
            onDismiss = { pinDialog = false; pendingEnable = false },
            onSet = { pin ->
                viewModel.setPin(pin)
                if (pendingEnable) viewModel.setLockEnabled(true)
                pendingEnable = false
                pinDialog = false
            },
        )
    }
    if (exportDialog) {
        PassphraseDialog(
            title = "导出配置（设置口令）",
            onDismiss = { exportDialog = false },
            onConfirm = { pw ->
                exportDialog = false
                pendingExportPw = pw
                exportLauncher.launch("pocketssh-backup.enc")
            },
        )
    }
    if (importPassDialog) {
        PassphraseDialog(
            title = "导入配置（输入口令）",
            onDismiss = { importPassDialog = false; pendingImportPayload = null },
            onConfirm = { pw ->
                pendingImportPayload?.let { viewModel.import(pw, it) }
                importPassDialog = false
                pendingImportPayload = null
            },
        )
    }
    if (sshDialog) {
        SshConfigDialog(
            onDismiss = { sshDialog = false },
            onConfirm = { text -> viewModel.importSshConfig(text); sshDialog = false },
        )
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(top = 8.dp),
    )
}

@Composable
private fun PinSetDialog(onDismiss: () -> Unit, onSet: (String) -> Unit) {
    var pin by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("设置 PIN") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = pin,
                    onValueChange = { pin = it.filter(Char::isDigit).take(12) },
                    label = { Text("PIN（4-12 位数字）") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = confirm,
                    onValueChange = { confirm = it.filter(Char::isDigit).take(12) },
                    label = { Text("确认 PIN") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth(),
                )
                error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                when {
                    pin.length < 4 -> error = "PIN 至少 4 位"
                    pin != confirm -> error = "两次输入不一致"
                    else -> onSet(pin)
                }
            }) { Text("保存") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
    )
}

@Composable
private fun PassphraseDialog(title: String, onDismiss: () -> Unit, onConfirm: (String) -> Unit) {
    var pw by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = pw,
                onValueChange = { pw = it },
                label = { Text("口令") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = {
            TextButton(onClick = { if (pw.isNotEmpty()) onConfirm(pw) }) { Text("确定") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
    )
}

@Composable
private fun ImportDialog(onDismiss: () -> Unit, onConfirm: (String, String) -> Unit) {
    var pw by remember { mutableStateOf("") }
    var payload by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("导入配置（加密）") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = pw,
                    onValueChange = { pw = it },
                    label = { Text("口令") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = payload,
                    onValueChange = { payload = it },
                    label = { Text("粘贴加密备份内容") },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 80.dp, max = 180.dp),
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { if (pw.isNotEmpty() && payload.isNotBlank()) onConfirm(pw, payload) }) { Text("导入") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
    )
}

@Composable
private fun SshConfigDialog(onDismiss: () -> Unit, onConfirm: (String) -> Unit) {
    var text by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("导入 ssh_config") },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                label = { Text("粘贴 ~/.ssh/config 内容") },
                modifier = Modifier.fillMaxWidth().heightIn(min = 100.dp, max = 200.dp),
            )
        },
        confirmButton = {
            TextButton(onClick = { if (text.isNotBlank()) onConfirm(text) }) { Text("导入") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
    )
}
