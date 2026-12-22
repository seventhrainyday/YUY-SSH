package com.pocketssh.ui.sftp

import android.content.Context
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.pocketssh.session.SessionManager
import com.pocketssh.ssh.SftpEntry
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject

data class SftpUiState(
    val path: String = "/",
    val entries: List<SftpEntry> = emptyList(),
    val loading: Boolean = false,
    val error: String? = null,
    val message: String? = null,
    val editingPath: String? = null,
    val editingContent: String = "",
)

@HiltViewModel
class SftpViewModel @Inject constructor(
    private val sessions: SessionManager,
    @ApplicationContext private val appContext: Context,
    savedStateHandle: SavedStateHandle,
) : ViewModel() {

    private val connectionId: Long = savedStateHandle.get<Long>("connectionId") ?: 0L
    private val _state = MutableStateFlow(SftpUiState())
    val state: StateFlow<SftpUiState> = _state.asStateFlow()

    init { refresh("/") }

    private fun handle() = sessions.handleFor(connectionId)

    fun refresh(path: String = _state.value.path) {
        viewModelScope.launch {
            val h = handle()
            if (h == null) {
                _state.update { it.copy(loading = false, error = "未连接：请先在终端连接该连接") }
                return@launch
            }
            _state.update { it.copy(loading = true, error = null) }
            try {
                val entries = withContext(Dispatchers.IO) { h.sftpList(path) }
                _state.update { it.copy(path = path, entries = entries, loading = false) }
            } catch (e: Throwable) {
                _state.update { it.copy(loading = false, error = e.message ?: "列目录失败") }
            }
        }
    }

    fun openDir(entry: SftpEntry) = refresh(entry.path)

    fun goUp() {
        val p = _state.value.path
        val parent = p.trimEnd('/').substringBeforeLast('/', "").ifEmpty { "/" }
        refresh(parent)
    }

    fun openFile(entry: SftpEntry) {
        viewModelScope.launch {
            try {
                val bytes = withContext(Dispatchers.IO) { handle()?.sftpRead(entry.path) }
                if (bytes == null) {
                    _state.update { it.copy(error = "未连接") }
                    return@launch
                }
                _state.update {
                    it.copy(editingPath = entry.path, editingContent = String(bytes, Charsets.UTF_8))
                }
            } catch (e: Throwable) {
                _state.update { it.copy(error = e.message ?: "读取失败") }
            }
        }
    }

    fun updateEditingContent(text: String) = _state.update { it.copy(editingContent = text) }

    fun cancelEdit() = _state.update { it.copy(editingPath = null, editingContent = "") }

    fun saveEdit() {
        val path = _state.value.editingPath ?: return
        val content = _state.value.editingContent
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) { handle()?.sftpWrite(path, content.toByteArray()) }
                _state.update { it.copy(editingPath = null, editingContent = "", message = "已保存 $path") }
                refresh(_state.value.path)
            } catch (e: Throwable) {
                _state.update { it.copy(error = e.message ?: "保存失败") }
            }
        }
    }

    fun upload(name: String, bytes: ByteArray) {
        val path = _state.value.path.trimEnd('/') + "/" + name
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) { handle()?.sftpWrite(path, bytes) }
                _state.update { it.copy(message = "已上传 $name") }
                refresh(_state.value.path)
            } catch (e: Throwable) {
                _state.update { it.copy(error = e.message ?: "上传失败") }
            }
        }
    }

    /** "Download" the currently edited file to app-private storage (MVP: no SAF export yet). */
    fun downloadCurrent() {
        val path = _state.value.editingPath ?: return
        val content = _state.value.editingContent
        viewModelScope.launch {
            try {
                val dir = File(appContext.filesDir, "downloads").apply { mkdirs() }
                val file = File(dir, path.substringAfterLast('/'))
                withContext(Dispatchers.IO) { file.writeBytes(content.toByteArray()) }
                _state.update { it.copy(message = "已下载到 ${file.absolutePath}") }
            } catch (e: Throwable) {
                _state.update { it.copy(error = e.message ?: "下载失败") }
            }
        }
    }

    fun clearStatus() = _state.update { it.copy(error = null, message = null) }
}
