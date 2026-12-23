package com.yuy.ssh.ui.auth

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.content.Context
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.yuy.ssh.data.crypto.SecretsStore
import com.yuy.ssh.data.dao.AuthDao
import com.yuy.ssh.data.dao.IdentityDao
import com.yuy.ssh.data.entity.AuthIdentityEntity
import com.yuy.ssh.data.entity.AuthMethod
import com.yuy.ssh.data.entity.CertificateEntity
import com.yuy.ssh.data.entity.IdentityEntity
import com.yuy.ssh.data.entity.PasswordEntryEntity
import com.yuy.ssh.lock.AppLockManager
import com.yuy.ssh.ssh.IdentityKeys
import com.yuy.ssh.ssh.KeyGen
import com.yuy.ssh.ssh.SshCert
import com.yuy.ssh.ui.connections.QrCode
import com.yuy.ssh.ui.lock.SensitiveGateDialog
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.inject.Inject

/** 6A 认证中心 ViewModel：身份 / 密钥 / 证书 / 密码 四类。 */
@HiltViewModel
class AuthCenterViewModel @Inject constructor(
    private val authDao: AuthDao,
    private val identityDao: IdentityDao,
    private val secretsStore: SecretsStore,
    val appLock: AppLockManager,
) : ViewModel() {

    val identities: StateFlow<List<AuthIdentityEntity>> =
        authDao.observeIdentities().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val keys: StateFlow<List<IdentityEntity>> =
        identityDao.observeAll().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val certs: StateFlow<List<CertificateEntity>> =
        authDao.observeCertificates().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val passwords: StateFlow<List<PasswordEntryEntity>> =
        authDao.observePasswords().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _usage = MutableStateFlow<Map<Long, Int>>(emptyMap())
    val usage: StateFlow<Map<Long, Int>> = _usage.asStateFlow()
    private val _affected = MutableStateFlow<Map<Long, List<String>>>(emptyMap())
    val affected: StateFlow<Map<Long, List<String>>> = _affected.asStateFlow()
    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    fun clearMessage() { _message.value = null }

    init {
        viewModelScope.launch {
            identities.collect { list ->
                _usage.value = list.associate { it.id to authDao.hostsUsingCount(it.id) }
                _affected.value = list.associate { it.id to authDao.hostsUsingNames(it.id) }
            }
        }
    }

    fun saveIdentity(existing: AuthIdentityEntity?, name: String, username: String,
                     method: AuthMethod, keyId: Long?, certId: Long?, passwordId: Long?) {
        if (name.isBlank()) return
        viewModelScope.launch {
            val now = System.currentTimeMillis()
            if (existing == null) {
                authDao.insertIdentity(
                    AuthIdentityEntity(name = name.trim(), username = username.trim(), method = method,
                        keyId = keyId, certId = certId, passwordId = passwordId, createdAt = now, updatedAt = now)
                )
            } else {
                authDao.updateIdentity(
                    existing.copy(name = name.trim(), username = username.trim(), method = method,
                        keyId = keyId, certId = certId, passwordId = passwordId, updatedAt = now)
                )
            }
        }
    }

    /** 删除身份：先把引用它的主机解绑（authIdentityId 置空），再删记录。 */
    fun deleteIdentity(e: AuthIdentityEntity) {
        viewModelScope.launch {
            authDao.connectionsUsing(e.id).forEach { c ->
                authDao.setConnectionIdentity(c.id, null, System.currentTimeMillis())
            }
            authDao.deleteIdentity(e.id)
        }
    }

    // ---- 密钥 ----
    fun generateKey(name: String, type: KeyGen.KeyType, passphrase: String) {
        if (name.isBlank()) return
        viewModelScope.launch {
            val g = KeyGen.generate(type, passphrase.takeIf { it.isNotEmpty() })
            val parsed = IdentityKeys.parse(g.publicKeyAuthorized)
            val alias = secretsStore.newAlias().also { secretsStore.put(it, g.privateKeyPem) }
            val passAlias = passphrase.takeIf { it.isNotEmpty() }?.let { p ->
                secretsStore.newAlias().also { secretsStore.put(it, p) }
            }
            val now = System.currentTimeMillis()
            identityDao.insert(
                IdentityEntity(name = name.trim(), keyType = parsed?.first ?: type.name.lowercase(),
                    publicKey = g.publicKeyAuthorized, fingerprint = parsed?.second ?: "",
                    secretAlias = alias, passphraseAlias = passAlias, comment = "", createdAt = now, updatedAt = now)
            )
        }
    }

    fun importKey(name: String, privatePem: String, publicLine: String, passphrase: String) {
        if (name.isBlank() || privatePem.isBlank()) return
        viewModelScope.launch {
            val parsed = IdentityKeys.parse(publicLine)
            val alias = secretsStore.newAlias().also { secretsStore.put(it, privatePem) }
            val passAlias = passphrase.takeIf { it.isNotEmpty() }?.let { p ->
                secretsStore.newAlias().also { secretsStore.put(it, p) }
            }
            val now = System.currentTimeMillis()
            identityDao.insert(
                IdentityEntity(name = name.trim(), keyType = parsed?.first ?: "", publicKey = publicLine.trim(),
                    fingerprint = parsed?.second ?: "", secretAlias = alias, passphraseAlias = passAlias,
                    comment = "", createdAt = now, updatedAt = now)
            )
        }
    }

    /** 私钥导出：必须已通过应用锁 PIN 验证（UI 层先验证再调用）；返回明文 PEM。 */
    suspend fun exportPrivateKey(key: IdentityEntity): String? =
        key.secretAlias?.let { runCatching { secretsStore.get(it) }.getOrNull() }

    fun deleteKey(key: IdentityEntity) {
        viewModelScope.launch {
            key.secretAlias?.let { runCatching { secretsStore.delete(it) } }
            key.passphraseAlias?.let { runCatching { secretsStore.delete(it) } }
            identityDao.deleteById(key.id)
        }
    }

    // ---- 证书 ----
    fun addCertificate(name: String, certLine: String, keyId: Long?) {
        val info = SshCert.parse(certLine)
        if (info == null) {
            _message.value = "无法识别：需要 ssh-rsa/ssh-ed25519/ecdsa-…-cert-v01@openssh.com 证书行"
            return
        }
        viewModelScope.launch {
            val now = System.currentTimeMillis()
            authDao.insertCertificate(
                CertificateEntity(
                    name = name.ifBlank { info.keyId.ifBlank { "证书" } },
                    certPublicKey = certLine.trim(),
                    keyId = keyId,
                    keyType = info.keyType,
                    principals = info.principals.joinToString(","),
                    validAfter = info.validAfter,
                    validBefore = info.validBefore,
                    fingerprint = info.fingerprint,
                    createdAt = now, updatedAt = now,
                )
            )
        }
    }

    fun deleteCertificate(c: CertificateEntity) {
        viewModelScope.launch { authDao.deleteCertificate(c.id) }
    }

    // ---- 密码 ----
    fun addPassword(name: String, username: String, value: String) {
        if (name.isBlank() || value.isEmpty()) return
        viewModelScope.launch {
            val alias = secretsStore.newAlias().also { secretsStore.put(it, value) }
            val now = System.currentTimeMillis()
            authDao.insertPassword(
                PasswordEntryEntity(name = name.trim(), username = username.trim(), secretAlias = alias,
                    note = "", createdAt = now, updatedAt = now)
            )
        }
    }

    fun deletePassword(e: PasswordEntryEntity) {
        viewModelScope.launch {
            e.secretAlias?.let { runCatching { secretsStore.delete(it) } }
            authDao.deletePassword(e.id)
        }
    }

    suspend fun revealPassword(e: PasswordEntryEntity): String? =
        e.secretAlias?.let { runCatching { secretsStore.get(it) }.getOrNull() }
}

private val DATE_FMT = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault())
fun formatEpoch(sec: Long): String = if (sec <= 0) "—" else DATE_FMT.format(Date(sec * 1000))

/** 证书状态：过期 / 7 天内到期 / 正常。 */
fun certStatus(validBefore: Long, nowSec: Long): String = when {
    validBefore <= 0 -> "长期"
    validBefore < nowSec -> "已过期"
    validBefore - nowSec <= 7 * 86400 -> "即将到期"
    else -> "有效"
}

@Composable
fun AuthCenterScreen(
    onBack: () -> Unit,
    onOpenIdentities: (() -> Unit)? = null,
    viewModel: AuthCenterViewModel = hiltViewModel(),
) {
    val identities by viewModel.identities.collectAsStateWithLifecycle()
    val keys by viewModel.keys.collectAsStateWithLifecycle()
    val certs by viewModel.certs.collectAsStateWithLifecycle()
    val passwords by viewModel.passwords.collectAsStateWithLifecycle()
    val usage by viewModel.usage.collectAsStateWithLifecycle()
    val affected by viewModel.affected.collectAsStateWithLifecycle()
    val message by viewModel.message.collectAsStateWithLifecycle()
    val ctx = LocalContext.current

    var tab by remember { mutableStateOf(0) }
    val titles = listOf("身份", "密钥", "证书", "密码")
    var showIdentityEdit by remember { mutableStateOf<AuthIdentityEntity?>(null) }
    var showIdentityNew by remember { mutableStateOf(false) }
    var pendingDeleteIdentity by remember { mutableStateOf<AuthIdentityEntity?>(null) }
    var showKeyNew by remember { mutableStateOf(false) }
    var showKeyImport by remember { mutableStateOf(false) }
    var showCertNew by remember { mutableStateOf(false) }
    var showPasswordNew by remember { mutableStateOf(false) }
    var revealFor by remember { mutableStateOf<PasswordEntryEntity?>(null) }
    var exportKeyFor by remember { mutableStateOf<IdentityEntity?>(null) }
    var pubkeyQrFor by remember { mutableStateOf<IdentityEntity?>(null) }

    Column(Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 4.dp, end = 12.dp, top = 8.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回") }
            Text("认证中心", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
        }
        TabRow(selectedTabIndex = tab) {
            titles.forEachIndexed { i, t ->
                Tab(selected = tab == i, onClick = { tab = i }, text = { Text(t) })
            }
        }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            when (tab) {
                0 -> IdentityTab(
                    identities = identities, usage = usage, keys = keys, certs = certs, passwords = passwords,
                    onEdit = { showIdentityEdit = it }, onDelete = { pendingDeleteIdentity = it },
                )
                1 -> KeyTab(keys = keys,
                    onCopy = { copyToClipboard(ctx, "公钥", it.publicKey); viewModel.clearMessage() },
                    onShare = {
                        val i = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"; putExtra(Intent.EXTRA_TEXT, it.publicKey)
                        }
                        runCatching { ctx.startActivity(Intent.createChooser(i, "分享公钥")) }
                    },
                    onExportPrivate = { exportKeyFor = it },
                    onShowQr = { pubkeyQrFor = it },
                    onDelete = { viewModel.deleteKey(it) }, onOpenManager = onOpenIdentities)
                2 -> CertTab(certs = certs, keys = keys, onDelete = { viewModel.deleteCertificate(it) })
                3 -> PasswordTab(passwords = passwords, onDelete = { viewModel.deletePassword(it) },
                    onReveal = { revealFor = it })
            }
            FloatingActionButton(
                onClick = {
                    when (tab) {
                        0 -> showIdentityNew = true
                        1 -> showKeyNew = true
                        2 -> showCertNew = true
                        3 -> showPasswordNew = true
                    }
                },
                modifier = Modifier.align(Alignment.BottomEnd).padding(20.dp),
            ) { Icon(Icons.Filled.Add, contentDescription = "新建") }
        }
    }

    if (showIdentityNew || showIdentityEdit != null) {
        IdentityEditDialog(
            existing = showIdentityEdit,
            keys = keys, certs = certs, passwords = passwords,
            onDismiss = { showIdentityNew = false; showIdentityEdit = null },
            onSave = { name, username, method, keyId, certId, passwordId ->
                viewModel.saveIdentity(showIdentityEdit, name, username, method, keyId, certId, passwordId)
                showIdentityNew = false; showIdentityEdit = null
            },
        )
    }
    pendingDeleteIdentity?.let { e ->
        val hosts = affected[e.id].orEmpty()
        AlertDialog(
            onDismissRequest = { pendingDeleteIdentity = null },
            title = { Text("删除身份「${e.name}」") },
            text = {
                if (hosts.isEmpty()) Text("该身份没有被主机引用。")
                else Text("该身份正被 ${hosts.size} 台主机使用：\n${hosts.joinToString("、")}\n\n删除后这些主机将失去认证方式（需要重新配置），确定删除？")
            },
            confirmButton = {
                TextButton(onClick = { viewModel.deleteIdentity(e); pendingDeleteIdentity = null }) {
                    Text(if (hosts.isEmpty()) "删除" else "仍要删除")
                }
            },
            dismissButton = { TextButton(onClick = { pendingDeleteIdentity = null }) { Text("取消") } },
        )
    }
    if (showKeyNew) {
        GenerateKeyDialog(
            onDismiss = { showKeyNew = false },
            onGenerate = { name, type, pass -> viewModel.generateKey(name, type, pass); showKeyNew = false },
        )
    }
    if (showKeyImport) {
        ImportKeyDialog(
            onDismiss = { showKeyImport = false },
            onImport = { name, pem, pub, pass -> viewModel.importKey(name, pem, pub, pass); showKeyImport = false },
        )
    }
    if (showCertNew) {
        ImportCertDialog(
            keys = keys,
            onDismiss = { showCertNew = false },
            onImport = { name, certLine, keyId -> viewModel.addCertificate(name, certLine, keyId); showCertNew = false },
        )
    }
    if (showPasswordNew) {
        AddPasswordDialog(
            onDismiss = { showPasswordNew = false },
            onAdd = { name, user, value -> viewModel.addPassword(name, user, value); showPasswordNew = false },
        )
    }
    revealFor?.let { e ->
        RevealPasswordDialog(
            entry = e,
            viewModel = viewModel,
            onDismiss = { revealFor = null },
        )
    }
    exportKeyFor?.let { k ->
        ExportPrivateKeyDialog(key = k, viewModel = viewModel, onDismiss = { exportKeyFor = null })
    }
    pubkeyQrFor?.let { k ->
        PubkeyQrDialog(key = k, onDismiss = { pubkeyQrFor = null })
    }
    message?.let { msg ->
        AlertDialog(onDismissRequest = { viewModel.clearMessage() }, title = { Text("提示") },
            text = { Text(msg) }, confirmButton = { TextButton(onClick = { viewModel.clearMessage() }) { Text("好") } })
    }
}

private fun copyToClipboard(ctx: Context, label: String, text: String) {
    val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    cm.setPrimaryClip(ClipData.newPlainText(label, text))
}

private fun methodLabel(m: AuthMethod) = when (m) {
    AuthMethod.PASSWORD -> "密码"
    AuthMethod.KEY -> "密钥"
    AuthMethod.CERT -> "证书"
}

@Composable
private fun IdentityTab(
    identities: List<AuthIdentityEntity>,
    usage: Map<Long, Int>,
    keys: List<IdentityEntity>,
    certs: List<CertificateEntity>,
    passwords: List<PasswordEntryEntity>,
    onEdit: (AuthIdentityEntity) -> Unit,
    onDelete: (AuthIdentityEntity) -> Unit,
) {
    if (identities.isEmpty()) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("还没有身份。点右下角 + 新建（名称 + 用户名 + 认证方式）。", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        return
    }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp)) {
        items(identities, key = { it.id }) { e ->
            val target = when (e.method) {
                AuthMethod.KEY -> keys.firstOrNull { it.id == e.keyId }?.name
                AuthMethod.CERT -> certs.firstOrNull { it.id == e.certId }?.name
                AuthMethod.PASSWORD -> passwords.firstOrNull { it.id == e.passwordId }?.name
            } ?: "未选择"
            com.yuy.ssh.ui.glass.GlassCard(modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp)) {
                Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(e.name, style = MaterialTheme.typography.titleMedium)
                        Text(
                            "用户 ${e.username.ifBlank { "—" }} · ${methodLabel(e.method)}：$target",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            "被 ${usage[e.id] ?: 0} 台主机使用",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                    IconButton(onClick = { onEdit(e) }) { Text("编辑", style = MaterialTheme.typography.labelMedium) }
                    IconButton(onClick = { onDelete(e) }) { Icon(Icons.Filled.Delete, contentDescription = "删除身份") }
                }
            }
        }
    }
}

@Composable
private fun KeyTab(
    keys: List<IdentityEntity>,
    onCopy: (IdentityEntity) -> Unit,
    onShare: (IdentityEntity) -> Unit,
    onExportPrivate: (IdentityEntity) -> Unit,
    onShowQr: (IdentityEntity) -> Unit,
    onDelete: (IdentityEntity) -> Unit,
    onOpenManager: (() -> Unit)?,
) {
    LazyColumn(Modifier.fillMaxSize(), contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp)) {
        if (keys.isEmpty()) {
            item { Text("还没有密钥。点右下角 + 生成 ed25519 / RSA 4096 / ECDSA，或导入私钥。", color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
        items(keys, key = { it.id }) { k ->
            com.yuy.ssh.ui.glass.GlassCard(modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp)) {
                Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(k.name, style = MaterialTheme.typography.titleMedium)
                        Text(k.keyType + " · " + k.fingerprint, style = MaterialTheme.typography.bodySmall,
                            fontFamily = FontFamily.Monospace, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        TextButton(onClick = { onExportPrivate(k) }, contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp)) {
                            Text("导出私钥…", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                    IconButton(onClick = { onShowQr(k) }) { Icon(Icons.Filled.QrCode2, contentDescription = "公钥二维码") }
                    IconButton(onClick = { onCopy(k) }) { Icon(Icons.Filled.ContentCopy, contentDescription = "复制公钥") }
                    IconButton(onClick = { onShare(k) }) { Icon(Icons.Filled.Share, contentDescription = "分享公钥") }
                    IconButton(onClick = { onDelete(k) }) { Icon(Icons.Filled.Delete, contentDescription = "删除密钥") }
                }
            }
        }
    }
}

@Composable
private fun CertTab(certs: List<CertificateEntity>, keys: List<IdentityEntity>, onDelete: (CertificateEntity) -> Unit) {
    val nowSec = System.currentTimeMillis() / 1000
    LazyColumn(Modifier.fillMaxSize(), contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp)) {
        if (certs.isEmpty()) {
            item { Text("还没有证书。点右下角 + 导入 *-cert.pub 并选择配对的私钥。", color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
        items(certs, key = { it.id }) { c ->
            val st = certStatus(c.validBefore, nowSec)
            val keyName = keys.firstOrNull { it.id == c.keyId }?.name ?: "未配对"
            com.yuy.ssh.ui.glass.GlassCard(modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp)) {
                Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(c.name, style = MaterialTheme.typography.titleMedium)
                        Text("principal：${c.principals.ifBlank { "—" }} · 私钥：$keyName", style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("有效期至 ${formatEpoch(c.validBefore)} · $st",
                            style = MaterialTheme.typography.bodySmall,
                            color = if (st == "已过期" || st == "即将到期") MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(c.fingerprint, style = MaterialTheme.typography.labelSmall, fontFamily = FontFamily.Monospace,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    IconButton(onClick = { onDelete(c) }) { Icon(Icons.Filled.Delete, contentDescription = "删除证书") }
                }
            }
        }
    }
}

@Composable
private fun PasswordTab(
    passwords: List<PasswordEntryEntity>,
    onDelete: (PasswordEntryEntity) -> Unit,
    onReveal: (PasswordEntryEntity) -> Unit,
) {
    LazyColumn(Modifier.fillMaxSize(), contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp)) {
        if (passwords.isEmpty()) {
            item { Text("还没有密码条目。密码密文单独保存，可被身份引用。", color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
        items(passwords, key = { it.id }) { p ->
            com.yuy.ssh.ui.glass.GlassCard(modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp)) {
                Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(p.name, style = MaterialTheme.typography.titleMedium)
                        Text("用户名 ${p.username.ifBlank { "—" }} · 已加密存储", style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    TextButton(onClick = { onReveal(p) }) { Text("查看") }
                    IconButton(onClick = { onDelete(p) }) { Icon(Icons.Filled.Delete, contentDescription = "删除密码") }
                }
            }
        }
    }
}

@Composable
private fun IdentityEditDialog(
    existing: AuthIdentityEntity?,
    keys: List<IdentityEntity>,
    certs: List<CertificateEntity>,
    passwords: List<PasswordEntryEntity>,
    onDismiss: () -> Unit,
    onSave: (String, String, AuthMethod, Long?, Long?, Long?) -> Unit,
) {
    var name by remember { mutableStateOf(existing?.name ?: "") }
    var username by remember { mutableStateOf(existing?.username ?: "") }
    var method by remember { mutableStateOf(existing?.method ?: AuthMethod.KEY) }
    var keyId by remember { mutableStateOf(existing?.keyId) }
    var certId by remember { mutableStateOf(existing?.certId) }
    var passwordId by remember { mutableStateOf(existing?.passwordId) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "新建身份" else "编辑身份") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("名称") }, singleLine = true)
                Spacer(Modifier.height(6.dp))
                OutlinedTextField(value = username, onValueChange = { username = it }, label = { Text("用户名") }, singleLine = true)
                Spacer(Modifier.height(8.dp))
                Text("认证方式", style = MaterialTheme.typography.labelMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    AuthMethod.entries.forEach { m ->
                        FilterChip(selected = method == m, onClick = { method = m }, label = { Text(methodLabel(m)) })
                    }
                }
                when (method) {
                    AuthMethod.KEY -> ChipPick(keys.map { it.id to it.name }, keyId) { keyId = it }
                    AuthMethod.CERT -> ChipPick(certs.map { it.id to it.name }, certId) { certId = it }
                    AuthMethod.PASSWORD -> ChipPick(passwords.map { it.id to it.name }, passwordId) { passwordId = it }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                onSave(name, username, method,
                    if (method == AuthMethod.KEY) keyId else null,
                    if (method == AuthMethod.CERT) certId else null,
                    if (method == AuthMethod.PASSWORD) passwordId else null)
            }) { Text("保存") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
    )
}

@Composable
private fun ChipPick(options: List<Pair<Long, String>>, selected: Long?, onPick: (Long) -> Unit) {
    if (options.isEmpty()) {
        Text("（没有可选条目，先去对应标签页新建）", style = MaterialTheme.typography.bodySmall)
        return
    }
    androidx.compose.foundation.layout.FlowRow(
        modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        options.forEach { (id, label) ->
            FilterChip(selected = selected == id, onClick = { onPick(id) }, label = { Text(label) })
        }
    }
}

@Composable
private fun GenerateKeyDialog(onDismiss: () -> Unit, onGenerate: (String, KeyGen.KeyType, String) -> Unit) {
    var name by remember { mutableStateOf("") }
    var type by remember { mutableStateOf(KeyGen.KeyType.ED25519) }
    var pass by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("新建密钥") },
        text = {
            Column {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("名称") }, singleLine = true)
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    KeyGen.KeyType.entries.forEach { t ->
                        FilterChip(selected = type == t, onClick = { type = t }, label = { Text(t.name) })
                    }
                }
                OutlinedTextField(value = pass, onValueChange = { pass = it }, label = { Text("口令（可选）") }, singleLine = true)
            }
        },
        confirmButton = { TextButton(onClick = { onGenerate(name, type, pass) }, enabled = name.isNotBlank()) { Text("生成") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
    )
}

@Composable
private fun ImportKeyDialog(onDismiss: () -> Unit, onImport: (String, String, String, String) -> Unit) {
    var name by remember { mutableStateOf("") }
    var pem by remember { mutableStateOf("") }
    var pub by remember { mutableStateOf("") }
    var pass by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("导入私钥") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("名称") }, singleLine = true)
                OutlinedTextField(value = pem, onValueChange = { pem = it }, label = { Text("私钥（PEM，含带口令）") })
                OutlinedTextField(value = pub, onValueChange = { pub = it }, label = { Text("公钥行（可选）") })
                OutlinedTextField(value = pass, onValueChange = { pass = it }, label = { Text("口令（可选）") }, singleLine = true)
            }
        },
        confirmButton = { TextButton(onClick = { onImport(name, pem, pub, pass) }, enabled = name.isNotBlank() && pem.isNotBlank()) { Text("导入") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
    )
}

@Composable
private fun ImportCertDialog(keys: List<IdentityEntity>, onDismiss: () -> Unit, onImport: (String, String, Long?) -> Unit) {
    var name by remember { mutableStateOf("") }
    var certLine by remember { mutableStateOf("") }
    var keyId by remember { mutableStateOf<Long?>(keys.firstOrNull()?.id) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("导入证书") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("名称（可选）") }, singleLine = true)
                OutlinedTextField(value = certLine, onValueChange = { certLine = it }, label = { Text("*-cert.pub 内容") })
                Text("配对私钥", style = MaterialTheme.typography.labelMedium)
                ChipPick(keys.map { it.id to it.name }, keyId) { keyId = it }
            }
        },
        confirmButton = { TextButton(onClick = { onImport(name, certLine, keyId) }, enabled = certLine.isNotBlank()) { Text("导入") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
    )
}

@Composable
private fun AddPasswordDialog(onDismiss: () -> Unit, onAdd: (String, String, String) -> Unit) {
    var name by remember { mutableStateOf("") }
    var user by remember { mutableStateOf("") }
    var value by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("新建密码条目") },
        text = {
            Column {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("名称") }, singleLine = true)
                OutlinedTextField(value = user, onValueChange = { user = it }, label = { Text("用户名（可选）") }, singleLine = true)
                OutlinedTextField(value = value, onValueChange = { value = it }, label = { Text("密码") }, singleLine = true)
            }
        },
        confirmButton = { TextButton(onClick = { onAdd(name, user, value) }, enabled = name.isNotBlank() && value.isNotEmpty()) { Text("保存") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
    )
}

/** 私钥导出：先过 SensitiveGateDialog（指纹 / PIN，二者都无则拒绝），再强警告确认，才显示明文。 */
@Composable
private fun ExportPrivateKeyDialog(key: IdentityEntity, viewModel: AuthCenterViewModel, onDismiss: () -> Unit) {
    var verified by remember { mutableStateOf(false) }
    var confirmed by remember { mutableStateOf(false) }
    var pem by remember { mutableStateOf<String?>(null) }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    if (!verified) {
        SensitiveGateDialog(
            title = "导出私钥「${key.name}」",
            subtitle = "需要指纹或应用锁 PIN 验证后才能导出私钥",
            lock = viewModel.appLock,
            onDismiss = onDismiss,
            onVerified = { verified = true },
        )
        return
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("导出私钥「${key.name}」") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                when {
                    pem != null -> Text(pem!!, fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodySmall)
                    !confirmed -> Text("警告：私钥一旦泄露，任何拿到它的人都能登录使用该密钥的所有主机。" +
                        "请只导出到可信位置，用完即删。", color = MaterialTheme.colorScheme.error)
                    else -> Text("警告：私钥一旦泄露，任何拿到它的人都能登录使用该密钥的所有主机。" +
                        "请只导出到可信位置，用完即删。点「我了解，显示私钥」继续。", color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = {
            when {
                pem != null -> TextButton(onClick = onDismiss) { Text("关闭") }
                !confirmed -> TextButton(onClick = { confirmed = true }) { Text("我了解") }
                else -> TextButton(onClick = {
                    scope.launch { pem = viewModel.exportPrivateKey(key) ?: "（读取失败）" }
                }) { Text("我了解，显示私钥") }
            }
        },
        dismissButton = if (pem == null) ({ TextButton(onClick = onDismiss) { Text("取消") } }) else null,
    )
}

/** 查看密码：必须过 SensitiveGateDialog（指纹 / PIN；未启用应用锁也不能绕过）。 */
@Composable
private fun RevealPasswordDialog(entry: PasswordEntryEntity, viewModel: AuthCenterViewModel, onDismiss: () -> Unit) {
    var verified by remember { mutableStateOf(false) }
    var revealed by remember { mutableStateOf<String?>(null) }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    if (!verified) {
        SensitiveGateDialog(
            title = "查看密码「${entry.name}」",
            subtitle = "需要指纹或应用锁 PIN 验证后才能查看密码",
            lock = viewModel.appLock,
            onDismiss = onDismiss,
            onVerified = { verified = true },
        )
        return
    }
    LaunchedEffect(entry.id) {
        if (revealed == null) revealed = viewModel.revealPassword(entry) ?: "（读取失败）"
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("密码「${entry.name}」") },
        text = {
            Column {
                Text("用户名：${entry.username.ifBlank { "—" }}", style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(6.dp))
                Text(revealed ?: "读取中…", fontFamily = FontFamily.Monospace)
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("关闭") } },
    )
}

/** 6B：密钥公钥二维码导出（只含公钥，不含私钥/口令）。 */
@Composable
private fun PubkeyQrDialog(key: IdentityEntity, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val text = key.publicKey.trim()
    val bitmap = remember(text) { QrCode.bitmap(text) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("公钥二维码 · ${key.name}") },
        text = {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (bitmap != null) {
                    Image(bitmap = bitmap.asImageBitmap(), contentDescription = "公钥二维码", modifier = Modifier.size(220.dp))
                } else {
                    Text("二维码生成失败，可使用下方文本。", style = MaterialTheme.typography.bodySmall)
                }
                Text("仅含公钥（可贴到服务器的 authorized_keys），不含私钥或口令。",
                    style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(key.fingerprint, style = MaterialTheme.typography.labelSmall, fontFamily = FontFamily.Monospace,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(text, fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.labelSmall, maxLines = 4)
            }
        },
        confirmButton = {
            TextButton(onClick = {
                copyToClipboard(ctx, "公钥", text)
                android.widget.Toast.makeText(ctx, "已复制公钥", android.widget.Toast.LENGTH_SHORT).show()
            }) { Text("复制公钥") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("关闭") } },
    )
}
