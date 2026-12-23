package com.yuy.ssh.ui.screens

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.yuy.ssh.backup.BackupManager
import com.yuy.ssh.backup.IdentityConflict
import com.yuy.ssh.backup.ImportSummary
import com.yuy.ssh.data.dao.IdentityDao
import com.yuy.ssh.data.dao.KnownHostDao
import com.yuy.ssh.data.entity.AuthType
import com.yuy.ssh.data.repo.PortForwardRepository
import com.yuy.ssh.data.repo.SnippetRepository
import com.yuy.ssh.diag.DiagLog
import com.yuy.ssh.diag.Diagnostics
import com.yuy.ssh.data.repo.ConnectionInput
import com.yuy.ssh.data.repo.ConnectionRepository
import com.yuy.ssh.data.settings.AppSettings
import com.yuy.ssh.lock.AppLockManager
import com.yuy.ssh.notify.ExpiryReminder
import com.yuy.ssh.notify.ExpiryWorker
import com.yuy.ssh.sshconfig.SshConfigParser
import com.yuy.ssh.ui.theme.ThemeMode
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val appLockManager: AppLockManager,
    private val backupManager: BackupManager,
    private val connectionRepo: ConnectionRepository,
    private val appSettings: AppSettings,
    private val expiryReminder: ExpiryReminder,
    private val identityDao: IdentityDao,
    private val knownHostDao: KnownHostDao,
    private val snippetRepository: SnippetRepository,
    private val portForwardRepository: PortForwardRepository,
    @ApplicationContext private val context: Context,
    syncManager: com.yuy.ssh.sync.SyncManager,
) : ViewModel() {

    /** 6B：同步状态（设置 → 数据 → 同步 行显示）。 */
    val syncStatus: StateFlow<com.yuy.ssh.sync.SyncStatus> = syncManager.status

    // ---- appearance / terminal prefs ----
    val themeMode = appSettings.themeMode
    val terminalThemeId = appSettings.terminalThemeId
    val terminalFontId = appSettings.terminalFontId
    fun setTerminalFontId(id: String) = appSettings.setTerminalFontId(id)
    val osc52Enabled = appSettings.osc52Enabled
    fun setOsc52Enabled(v: Boolean) = appSettings.setOsc52Enabled(v)

    // ---- 1.7.3: terminal copy enhancements ----
    val copySmartJoin = appSettings.copySmartJoin
    fun setCopySmartJoin(v: Boolean) = appSettings.setCopySmartJoin(v)
    val linkDetectionEnabled = appSettings.linkDetectionEnabled
    fun setLinkDetectionEnabled(v: Boolean) = appSettings.setLinkDetectionEnabled(v)
    val clipboardHistoryEnabled = appSettings.clipboardHistoryEnabled
    fun setClipboardHistoryEnabled(v: Boolean) = appSettings.setClipboardHistoryEnabled(v)
    fun clearClipboardHistory() = appSettings.clearClipboardHistory()

    /** Copies a user-picked TTF/OTF into app files and selects it. */
    fun importTerminalFont(uri: android.net.Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                val dst = File(context.filesDir, "terminal_font_imported.ttf")
                context.contentResolver.openInputStream(uri)?.use { input ->
                    dst.outputStream().use { out -> input.copyTo(out) }
                } ?: return@runCatching
                appSettings.setTerminalImportedFontPath(dst.absolutePath)
                appSettings.setTerminalFontId(com.yuy.ssh.ui.theme.TerminalFonts.IMPORTED_ID)
            }.onFailure {
                DiagLog.add("font", "导入字体失败: " + it.javaClass.simpleName)
            }
        }
    }
    val terminalFontSp = appSettings.terminalFontSp
    val keepScreenOn = appSettings.keepScreenOn
    val keyboardTwoRows = appSettings.keyboardTwoRows

    fun setThemeMode(mode: ThemeMode) = appSettings.setThemeMode(mode)
    fun setTerminalTheme(id: String) = appSettings.setTerminalThemeId(id)
    fun setTerminalThemeManual(id: String) = appSettings.setTerminalThemeIdManual(id)
    fun changeFontSize(delta: Float) =
        appSettings.setTerminalFontSp((appSettings.terminalFontSp.value + delta).coerceIn(6f, 24f))
    fun setKeepScreenOn(v: Boolean) = appSettings.setKeepScreenOn(v)
    fun setKeyboardTwoRows(v: Boolean) = appSettings.setKeyboardTwoRows(v)

    val lockTimeoutSeconds = MutableStateFlow(appLockManager.lockTimeoutSeconds())
    fun setLockTimeout(sec: Int) {
        appLockManager.setLockTimeoutSeconds(sec)
        lockTimeoutSeconds.value = sec
    }

    val expiryReminderEnabled = appSettings.expiryReminderEnabled
    fun setExpiryReminder(v: Boolean) {
        appSettings.setExpiryReminderEnabled(v)
        if (v) {
            ExpiryWorker.schedule(context)
            viewModelScope.launch { runCatching { expiryReminder.checkAndNotify() } }
        } else {
            ExpiryWorker.cancel(context)
        }
    }

    val secureScreen = appSettings.secureScreen
    val clearClipboardOnBg = appSettings.clearClipboardOnBackground
    fun setSecureScreen(v: Boolean) = appSettings.setSecureScreen(v)
    fun setClearClipboardOnBg(v: Boolean) = appSettings.setClearClipboardOnBackground(v)

    val lockEnabled = MutableStateFlow(appLockManager.isEnabled())
    val biometricEnabled = MutableStateFlow(appLockManager.isBiometricEnabled())
    val hasPin = MutableStateFlow(appLockManager.hasPin())

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    fun clearMessage() { _message.value = null }

    fun setPin(pin: String) {
        appLockManager.setPin(pin)
        hasPin.value = true
        _message.value = "已设置 PIN"
    }

    fun setLockEnabled(enabled: Boolean) {
        appLockManager.setEnabled(enabled)
        lockEnabled.value = enabled
    }

    fun setBiometricEnabled(enabled: Boolean) {
        appLockManager.setBiometricEnabled(enabled)
        biometricEnabled.value = enabled
    }

    fun exportToUri(passphrase: String, uri: Uri) {
        viewModelScope.launch {
            try {
                val payload = backupManager.exportEncrypted(passphrase)
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri)?.use { it.write(payload.toByteArray()) }
                        ?: error("无法写入所选文件")
                }
                _message.value = "已导出加密配置"
            } catch (e: Throwable) {
                _message.value = "导出失败：${e.message ?: e.javaClass.simpleName}"
            }
        }
    }

    private val _importSummary = MutableStateFlow<ImportSummary?>(null)
    val importSummary: StateFlow<ImportSummary?> = _importSummary.asStateFlow()
    fun clearImportSummary() { _importSummary.value = null }

    fun import(passphrase: String, payload: String, conflict: IdentityConflict = IdentityConflict.SKIP) {
        viewModelScope.launch {
            try {
                val s = backupManager.importEncrypted(passphrase, payload, conflict)
                _importSummary.value = s
                _message.value = "已导入 ${s.connections} 连接 / ${s.identities} 密钥"
            } catch (e: Throwable) {
                DiagLog.add("backup", "导入失败: " + e.javaClass.simpleName + ": " + e.message)
                _message.value = "导入失败：${e.message ?: e.javaClass.simpleName}"
            }
        }
    }

    fun importSshConfig(text: String) {
        viewModelScope.launch {
            val hosts = SshConfigParser.parse(text)
            if (hosts.isEmpty()) {
                _message.value = "未解析到主机（检查 Host/HostName）"
                return@launch
            }
            val existing = connectionRepo.observeConnections().first()
            val plan = com.yuy.ssh.sshconfig.SshConfigImport.plan(
                hosts = hosts,
                existing = existing.map { com.yuy.ssh.sshconfig.SshExistingConn(it.connection.id, it.connection.name, it.connection.host) },
                identityNames = identityDao.getAll().map { it.name }.toSet(),
            )
            val identities = identityDao.getAll()
            val nameToId = existing.associate { it.connection.name to it.connection.id }.toMutableMap()
            var created = 0
            var updated = 0
            var keyBound = 0
            var jumpBound = 0
            for (item in plan.items) {
                val h = item.host
                val id = item.existingConnectionId ?: connectionRepo.saveConnection(
                    ConnectionInput(
                        name = h.alias,
                        host = h.hostName,
                        port = h.port,
                        username = h.user ?: "",
                        authType = AuthType.PASSWORD,
                    )
                ).also { created++ }
                if (item.existingConnectionId != null) updated++
                nameToId[h.alias] = id
                item.identityName?.let { n ->
                    identities.firstOrNull { it.name == n }?.let {
                        connectionRepo.setConnectionIdentity(id, it.id)
                        keyBound++
                    }
                }
                if (item.jumpNames.isNotEmpty()) {
                    val jumpIds = item.jumpNames.mapNotNull { nameToId[it] }.filter { it != id }
                    if (jumpIds.isNotEmpty()) {
                        connectionRepo.setJumpChain(id, jumpIds)
                        jumpBound++
                    }
                }
            }
            val head = "已导入 ${plan.items.size} 台（新建 $created / 已存在 $updated）"
            val binds = buildString {
                if (keyBound > 0) append("，绑定密钥 $keyBound")
                if (jumpBound > 0) append("，绑定跳板 $jumpBound")
            }
            _message.value = if (plan.warnings.isEmpty()) head + binds
            else head + binds + "\n" + plan.warnings.joinToString("\n") { "· $it" }
        }
    }

    /** Builds a redacted diagnostic bundle and opens the system share sheet. */
    fun exportDiagnostics() {
        viewModelScope.launch {
            val counts = Diagnostics.Counts(
                connections = runCatching { connectionRepo.observeConnections().first().size }.getOrDefault(0),
                snippets = runCatching { snippetRepository.observeAll().first().size }.getOrDefault(0),
                identities = runCatching { identityDao.getAll().size }.getOrDefault(0),
                knownHosts = runCatching { knownHostDao.observeAll().first().size }.getOrDefault(0),
                proxies = runCatching { connectionRepo.observeProxies().first().size }.getOrDefault(0),
                forwards = runCatching { portForwardRepository.getAll().size }.getOrDefault(0),
            )
            val text = Diagnostics.build(
                context = context,
                counts = counts,
                theme = appSettings.themeMode.value.name,
                terminalTheme = appSettings.terminalThemeId.value,
                terminalFontSp = appSettings.terminalFontSp.value,
            )
            val send = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(android.content.Intent.EXTRA_SUBJECT, "YUY-SSH 诊断包")
                putExtra(android.content.Intent.EXTRA_TEXT, text)
            }
            runCatching {
                context.startActivity(
                    android.content.Intent.createChooser(send, "分享诊断包")
                        .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            }
        }
    }
}
