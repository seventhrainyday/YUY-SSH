package com.yuy.ssh.ui.identities

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.yuy.ssh.data.crypto.SecretsStore
import com.yuy.ssh.data.dao.IdentityDao
import com.yuy.ssh.data.entity.IdentityEntity
import com.yuy.ssh.data.model.ConnectionWithTags
import com.yuy.ssh.data.repo.ConnectionRepository
import com.yuy.ssh.ssh.IdentityKeys
import com.yuy.ssh.ssh.KeyGen
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class IdentitiesViewModel @Inject constructor(
    private val dao: IdentityDao,
    private val secretsStore: SecretsStore,
    private val repo: ConnectionRepository,
) : ViewModel() {

    val identities: StateFlow<List<IdentityEntity>> =
        dao.observeAll().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val connections: StateFlow<List<ConnectionWithTags>> =
        repo.observeConnections().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun generate(name: String, type: KeyGen.KeyType, passphrase: String) {
        if (name.isBlank()) return
        viewModelScope.launch {
            val g = KeyGen.generate(type, passphrase.takeIf { it.isNotEmpty() })
            val parsed = IdentityKeys.parse(g.publicKeyAuthorized)
            val alias = secretsStore.newAlias().also { secretsStore.put(it, g.privateKeyPem) }
            val passAlias = passphrase.takeIf { it.isNotEmpty() }?.let { p ->
                secretsStore.newAlias().also { secretsStore.put(it, p) }
            }
            val now = System.currentTimeMillis()
            dao.insert(
                IdentityEntity(
                    name = name.trim(),
                    keyType = parsed?.first ?: type.name.lowercase(),
                    publicKey = g.publicKeyAuthorized,
                    fingerprint = parsed?.second ?: "",
                    secretAlias = alias,
                    passphraseAlias = passAlias,
                    comment = "",
                    createdAt = now,
                    updatedAt = now,
                )
            )
        }
    }

    fun import(name: String, privatePem: String, publicKeyLine: String, passphrase: String) {
        if (name.isBlank() || privatePem.isBlank()) return
        viewModelScope.launch {
            val parsed = IdentityKeys.parse(publicKeyLine)
            val alias = secretsStore.newAlias().also { secretsStore.put(it, privatePem) }
            val passAlias = passphrase.takeIf { it.isNotEmpty() }?.let { p ->
                secretsStore.newAlias().also { secretsStore.put(it, p) }
            }
            val now = System.currentTimeMillis()
            dao.insert(
                IdentityEntity(
                    name = name.trim(),
                    keyType = parsed?.first ?: "",
                    publicKey = publicKeyLine.trim(),
                    fingerprint = parsed?.second ?: "",
                    secretAlias = alias,
                    passphraseAlias = passAlias,
                    comment = "",
                    createdAt = now,
                    updatedAt = now,
                )
            )
        }
    }

    fun delete(identity: IdentityEntity) {
        viewModelScope.launch {
            // unbind connections that reference it first
            connections.value.filter { it.connection.identityId == identity.id }.forEach {
                repo.setConnectionIdentity(it.connection.id, null)
            }
            identity.secretAlias?.let { runCatching { secretsStore.delete(it) } }
            identity.passphraseAlias?.let { runCatching { secretsStore.delete(it) } }
            dao.deleteById(identity.id)
        }
    }

    fun setBinding(identityId: Long, selectedConnectionIds: Set<Long>) {
        viewModelScope.launch {
            val current = connections.value
            for (cw in current) {
                val bound = cw.connection.identityId
                val want = cw.connection.id in selectedConnectionIds
                if (want && bound != identityId) repo.setConnectionIdentity(cw.connection.id, identityId)
                if (!want && bound == identityId) repo.setConnectionIdentity(cw.connection.id, null)
            }
        }
    }
}

@Composable
fun IdentitiesScreen(
    onBack: () -> Unit,
    viewModel: IdentitiesViewModel = hiltViewModel(),
) {
    val identities by viewModel.identities.collectAsStateWithLifecycle()
    val connections by viewModel.connections.collectAsStateWithLifecycle()
    val ctx = LocalContext.current

    var showAdd by remember { mutableStateOf(false) }
    var pendingDelete by remember { mutableStateOf<IdentityEntity?>(null) }
    var bindFor by remember { mutableStateOf<IdentityEntity?>(null) }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(start = 4.dp, end = 12.dp, top = 8.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回") }
                Text("密钥库", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                Text("${identities.size}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }

            if (identities.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("还没有密钥。点右下角 + 生成或导入。", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            } else {
                LazyColumn(modifier = Modifier.fillMaxSize(), contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 96.dp)) {
                    items(identities, key = { it.id }) { idt ->
                        val boundCount = connections.count { it.connection.identityId == idt.id }
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(start = 20.dp, top = 10.dp, bottom = 10.dp, end = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(idt.name, style = MaterialTheme.typography.titleSmall)
                                Text(
                                    (if (idt.keyType.isNotBlank()) idt.keyType + " · " else "") + (idt.fingerprint.ifBlank { "（无公钥指纹）" }),
                                    fontFamily = FontFamily.Monospace,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Text(
                                    "已绑定 $boundCount 台主机",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                            TextButton(onClick = { copyText(ctx, idt.publicKey) }) { Text("复制公钥") }
                            TextButton(onClick = { bindFor = idt }) { Text("绑定") }
                            IconButton(onClick = { pendingDelete = idt }) { Icon(Icons.Filled.Delete, contentDescription = "删除") }
                        }
                    }
                }
            }
        }

        FloatingActionButton(
            onClick = { showAdd = true },
            modifier = Modifier.align(Alignment.BottomEnd).padding(20.dp),
        ) { Icon(Icons.Filled.Add, contentDescription = "新建密钥") }
    }

    if (showAdd) {
        AddIdentityDialog(
            onDismiss = { showAdd = false },
            onGenerate = { n, t, p -> viewModel.generate(n, t, p); showAdd = false },
            onImport = { n, pem, pub, p -> viewModel.import(n, pem, pub, p); showAdd = false },
        )
    }
    pendingDelete?.let { idt ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("删除密钥") },
            text = { Text("确定删除「${idt.name}」？已绑定它的主机会解除绑定。") },
            confirmButton = {
                TextButton(onClick = { viewModel.delete(idt); pendingDelete = null }) {
                    Text("删除", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = { pendingDelete = null }) { Text("取消") } },
        )
    }
    bindFor?.let { idt ->
        BindDialog(
            identity = idt,
            connections = connections,
            onDismiss = { bindFor = null },
            onApply = { selected -> viewModel.setBinding(idt.id, selected); bindFor = null },
        )
    }
}

private fun copyText(ctx: Context, text: String) {
    val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    cm.setPrimaryClip(ClipData.newPlainText("public_key", text))
}

@Composable
private fun BindDialog(
    identity: IdentityEntity,
    connections: List<ConnectionWithTags>,
    onDismiss: () -> Unit,
    onApply: (Set<Long>) -> Unit,
) {
    var selected by remember {
        mutableStateOf(connections.filter { it.connection.identityId == identity.id }.map { it.connection.id }.toSet())
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("绑定到主机") },
        text = {
            if (connections.isEmpty()) {
                Text("还没有主机")
            } else {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    connections.forEach { cw ->
                        val c = cw.connection
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(
                                checked = c.id in selected,
                                onCheckedChange = { chk ->
                                    selected = if (chk) selected + c.id else selected - c.id
                                },
                            )
                            Column {
                                Text(c.name.ifBlank { "(未命名)" }, style = MaterialTheme.typography.bodyMedium)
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
        },
        confirmButton = { TextButton(onClick = { onApply(selected) }) { Text("保存") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
    )
}

@Composable
private fun AddIdentityDialog(
    onDismiss: () -> Unit,
    onGenerate: (String, KeyGen.KeyType, String) -> Unit,
    onImport: (String, String, String, String) -> Unit,
) {
    var mode by remember { mutableStateOf(0) } // 0 = generate, 1 = import
    var name by remember { mutableStateOf("") }
    var type by remember { mutableStateOf(KeyGen.KeyType.ED25519) }
    var passphrase by remember { mutableStateOf("") }
    var privatePem by remember { mutableStateOf("") }
    var publicLine by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("新建密钥") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = mode == 0, onClick = { mode = 0 }, label = { Text("生成") })
                    FilterChip(selected = mode == 1, onClick = { mode = 1 }, label = { Text("导入") })
                }
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("名称") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(
                    value = passphrase, onValueChange = { passphrase = it },
                    label = { Text("口令（可选）") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                )
                if (mode == 0) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        KeyGen.KeyType.entries.forEach { kt ->
                            FilterChip(selected = type == kt, onClick = { type = kt }, label = { Text(kt.name) })
                        }
                    }
                } else {
                    OutlinedTextField(
                        value = privatePem, onValueChange = { privatePem = it },
                        label = { Text("私钥 PEM（必填）") }, modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = publicLine, onValueChange = { publicLine = it },
                        label = { Text("公钥行（可选，ssh-ed25519 AAAA…）") }, singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                if (mode == 0) onGenerate(name, type, passphrase)
                else onImport(name, privatePem, publicLine, passphrase)
            }) { Text(if (mode == 0) "生成" else "导入") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
    )
}
