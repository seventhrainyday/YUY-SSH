package com.pocketssh.ui.screens

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.pocketssh.backup.BackupManager
import com.pocketssh.data.entity.AuthType
import com.pocketssh.data.repo.ConnectionInput
import com.pocketssh.data.repo.ConnectionRepository
import com.pocketssh.lock.AppLockManager
import com.pocketssh.sshconfig.SshConfigParser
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
    @ApplicationContext private val context: Context,
) : ViewModel() {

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

    fun import(passphrase: String, payload: String) {
        viewModelScope.launch {
            try {
                val s = backupManager.importEncrypted(passphrase, payload)
                _message.value =
                    "已导入：连接 ${s.connections}、片段 ${s.snippets}、已知主机 ${s.knownHosts}、代理 ${s.proxies}、转发 ${s.portForwards}"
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
