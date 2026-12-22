package com.yuy.ssh.ui.qr

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.yuy.ssh.data.repo.ConnectionInput
import com.yuy.ssh.data.repo.ConnectionRepository
import com.yuy.ssh.ui.connections.ConnectionQr
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class QrImportViewModel @Inject constructor(
    private val repo: ConnectionRepository,
) : ViewModel() {
    private val _message = MutableStateFlow<String?>(null)
    val message = _message.asStateFlow()

    fun clearMessage() { _message.value = null }

    fun import(text: String) {
        val q = ConnectionQr.decode(text)
        if (q == null) {
            _message.value = "无法识别的内容：请粘贴以 YUYSSH1: 开头的文本"
            return
        }
        viewModelScope.launch {
            repo.saveConnection(
                ConnectionInput(
                    name = q.name,
                    host = q.host,
                    port = q.port,
                    username = q.username,
                    authType = q.authType,
                    secret = "",
                    vendor = q.vendor,
                    region = q.region,
                    notes = q.notes,
                    expireAt = q.expireAt,
                    groupName = q.groupName,
                    tagNames = q.tagNames,
                    isFavorite = false,
                )
            )
            _message.value = "已导入：${q.name}（不含密码，请到编辑页补填凭据）"
        }
    }
}

@Composable
fun QrImportScreen(
    onBack: () -> Unit,
    onScan: () -> Unit = {},
    viewModel: QrImportViewModel = hiltViewModel(),
) {
    val message by viewModel.message.collectAsStateWithLifecycle()
    val ctx = LocalContext.current
    var text by remember { mutableStateOf("") }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 4.dp, end = 12.dp, top = 8.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回") }
            Text("二维码导入连接", style = MaterialTheme.typography.titleLarge)
        }

        Column(modifier = Modifier.fillMaxWidth().padding(20.dp)) {
            Text(
                "把另一台设备「导出二维码」的文本粘贴到这里（不含密码）。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                label = { Text("二维码内容") },
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
            )
            Row(modifier = Modifier.padding(top = 8.dp)) {
                TextButton(onClick = onScan) { Text("扫描二维码") }
                TextButton(onClick = {
                    val cm = ctx.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                    val clip = cm.primaryClip?.getItemAt(0)?.coerceToText(ctx)?.toString()
                    if (!clip.isNullOrBlank()) text = clip
                }) { Text("从剪贴板粘贴") }
                TextButton(onClick = { viewModel.import(text) }, enabled = text.isNotBlank()) { Text("导入") }
            }
            message?.let {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary, modifier = Modifier.weight(1f))
                    TextButton(onClick = viewModel::clearMessage) { Text("知道了") }
                }
            }
        }
    }
}
