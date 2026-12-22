package com.yuy.ssh.ui.screens

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.yuy.ssh.backup.BackupManager
import com.yuy.ssh.backup.IdentityConflict
import com.yuy.ssh.backup.ImportSummary
import com.yuy.ssh.data.entity.AuthType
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
    @ApplicationContext private val context: Context,
) : ViewModel() {

    // ---- appearance / terminal prefs ----
    val themeMode = appSettings.themeMode
    val terminalThemeId = appSettings.terminalThemeId
    val terminalFontSp = appSettings.terminalFontSp
    val keepScreenOn = appSettings.keepScreenOn
    val keyboardTwoRows = appSettings.keyboardTwoRows

    fun setThemeMode(mode: ThemeMode) = appSettings.setThemeMode(mode)
    fun setTerminalTheme(id: String) = appSettings.setTerminalThemeId(id)
    fun changeFontSize(delta: Float) =
        appSettings.setTerminalFontSp((appSettings.terminalFontSp.value + delta).coerceIn(8f, 24f))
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
                _message.value = "导入失败：${e.message ?: e.javaClass.simpleName}"
            }
        }
    }

    fun importSshConfig(text: String) {
        viewModelScope.launch {
            val hosts = SshConfigParser.parse(text)
            var n = 0
            for (h in hosts) {
                connectionRepo.saveConnection(
                    ConnectionInput(
                        name = h.alias,
                        host = h.hostName,
                        port = h.port,
                        username = h.user ?: "",
                        authType = AuthType.PASSWORD,
                    )
                )
                n++
            }
            _message.value = if (hosts.isEmpty()) "未解析到主机（检查 Host/HostName）" else "已导入 $n 台（ssh_config）"
        }
    }
}
