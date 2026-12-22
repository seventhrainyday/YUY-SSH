package com.yuy.ssh.ui.sftp

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.yuy.ssh.session.SftpManager
import com.yuy.ssh.session.SftpTransferManager
import com.yuy.ssh.ssh.SftpEntry
import com.yuy.ssh.ssh.SftpException
import com.yuy.ssh.ssh.SftpSession
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import javax.inject.Inject

data class SftpEdit(
    val path: String,
    val content: String,
    val original: String,
    val hadCrlf: Boolean,
) {
    val modified: Boolean get() = content != original
}

data class UploadPlan(val name: String, val targetPath: String, val exists: Boolean)

data class SftpUiState(
    val connected: Boolean = false,
    val connecting: Boolean = false,
    val home: String = "/",
    val path: String = "/",
    val entries: List<SftpEntry> = emptyList(),
    val loading: Boolean = false,
    val error: String? = null,
    val errorDetail: String? = null,
    val message: String? = null,
    val query: String = "",
    val showHidden: Boolean = false,
    val sort: SftpSort = SftpSort.NAME,
    val ascending: Boolean = true,
    val selection: Set<String> = emptySet(),
    val detail: SftpEntry? = null,
    val edit: SftpEdit? = null,
    val sharePath: String? = null,
)

@HiltViewModel
class SftpViewModel @Inject constructor(
    private val sftpManager: SftpManager,
    private val transferManager: SftpTransferManager,
    @ApplicationContext private val appContext: Context,
    savedStateHandle: SavedStateHandle,
) : ViewModel() {

    private val connectionId: Long = savedStateHandle.get<Long>("connectionId") ?: 0L
    private var session: SftpSession? = null
    private var all: List<SftpEntry> = emptyList()

    private val _state = MutableStateFlow(SftpUiState())
    val state: StateFlow<SftpUiState> = _state.asStateFlow()

    val transfers = transferManager.items
    val hostKeyPrompt = sftpManager.hostKeyPrompt

    init {
        viewModelScope.launch { connect() }
    }

    override fun onCleared() {
        super.onCleared()
        sftpManager.release(connectionId)
    }

    private suspend fun connect() {
        _state.update { it.copy(connecting = true, error = null, errorDetail = null) }
        try {
            val s = withContext(Dispatchers.IO) { sftpManager.acquire(connectionId) }
            session = s
            val home = withContext(Dispatchers.IO) { s.home }
            _state.update { it.copy(connected = true, connecting = false, home = home, path = home) }
            loadDir(home)
        } catch (e: Throwable) {
            _state.update { it.copy(connecting = false, connected = false, error = errText(e), errorDetail = errDetail(e)) }
        }
    }

    fun reconnect() {
        if (_state.value.connecting) return
        viewModelScope.launch { connect() }
    }

    private fun loadDir(path: String) {
        viewModelScope.launch {
            val s = session
            if (s == null) {
                _state.update { it.copy(error = "未连接", errorDetail = null) }
                return@launch
            }
            _state.update { it.copy(loading = true, error = null, errorDetail = null) }
            try {
                val list = withContext(Dispatchers.IO) { s.list(path) }
                all = list
                _state.update {
                    it.copy(
                        loading = false,
                        path = path,
                        entries = SftpFormat.filterAndSort(list, it.query, it.showHidden, it.sort, it.ascending),
                    )
                }
            } catch (e: Throwable) {
                _state.update { it.copy(loading = false, error = errText(e), errorDetail = errDetail(e)) }
            }
        }
    }

    private fun reapply() {
        _state.update {
            it.copy(entries = SftpFormat.filterAndSort(all, it.query, it.showHidden, it.sort, it.ascending))
        }
    }

    fun refresh() = loadDir(_state.value.path)
    fun onQuery(q: String) { _state.update { it.copy(query = q) }; reapply() }
    fun toggleHidden() { _state.update { it.copy(showHidden = !it.showHidden) }; reapply() }
    fun setSort(sort: SftpSort) {
        _state.update {
            if (it.sort == sort) it.copy(ascending = !it.ascending) else it.copy(sort = sort, ascending = true)
        }
        reapply()
    }
    fun navigateTo(path: String) { _state.update { it.copy(selection = emptySet()) }; loadDir(path) }
    fun up() = navigateTo(SftpFormat.parentOf(_state.value.path))
    fun goHome() = navigateTo(_state.value.home)

    fun open(e: SftpEntry) {
        if (e.isDir) loadDir(e.path) else openForEdit(e)
    }

    fun toggleSelect(path: String) {
        _state.update {
            val sel = if (path in it.selection) it.selection - path else it.selection + path
            it.copy(selection = sel)
        }
    }
    fun clearSelection() = _state.update { it.copy(selection = emptySet()) }
    fun selectAllVisible() = _state.update { s -> s.copy(selection = s.entries.map { it.path }.toSet()) }

    fun mkdir(name: String) = runSimple("新建文件夹") { s -> s.mkdir(SftpFormat.joinPath(_state.value.path, name)) }
    fun newFile(name: String) = runSimple("新建文件") { s ->
        val path = SftpFormat.joinPath(_state.value.path, name)
        s.upload(path, ByteArrayInputStream(ByteArray(0)), 0) { _, _ -> true }
    }
    fun rename(entry: SftpEntry, newName: String) = runSimple("重命名") { s ->
        s.rename(entry.path, SftpFormat.joinPath(SftpFormat.parentOf(entry.path), newName))
    }
    fun deleteSelected() {
        val targets = all.filter { it.path in _state.value.selection }
        if (targets.isEmpty()) return
        runSimple("删除") { s -> targets.forEach { s.delete(it.path) } }
        _state.update { it.copy(selection = emptySet()) }
    }
    fun chmod(entry: SftpEntry, mode: Int) = runSimple("修改权限") { s -> s.chmod(entry.path, mode) }

    fun loadDetail(entry: SftpEntry) {
        viewModelScope.launch {
            val s = session ?: return@launch
            try {
                val st = withContext(Dispatchers.IO) { s.stat(entry.path) }
                _state.update { it.copy(detail = st) }
            } catch (e: Throwable) {
                _state.update { it.copy(error = errText(e), errorDetail = errDetail(e)) }
            }
        }
    }
    fun clearDetail() = _state.update { it.copy(detail = null) }

    // ---- text editor ----
    fun openForEdit(entry: SftpEntry) {
        viewModelScope.launch {
            val s = session ?: return@launch
            try {
                val st = withContext(Dispatchers.IO) { runCatching { s.stat(entry.path) }.getOrNull() }
                if (st != null && st.size > MAX_EDIT_BYTES) {
                    _state.update { it.copy(error = "文件过大（${SftpFormat.humanSize(st.size)}），不能在线编辑（上限 2MB）") }
                    return@launch
                }
                val buf = withContext(Dispatchers.IO) {
                    val baos = ByteArrayOutputStream()
                    s.download(entry.path, baos) { _, _ -> true }
                    baos.toByteArray()
                }
                if (!SftpFormat.isProbablyText(buf)) {
                    _state.update { it.copy(error = "这是二进制文件，无法当文本编辑") }
                    return@launch
                }
                val content = String(buf, Charsets.UTF_8)
                _state.update {
                    it.copy(edit = SftpEdit(entry.path, content, content, content.contains("\r\n")))
                }
            } catch (e: Throwable) {
                _state.update { it.copy(error = errText(e), errorDetail = errDetail(e)) }
            }
        }
    }

    fun updateEdit(text: String) = _state.update { s -> s.copy(edit = s.edit?.copy(content = text)) }
    fun cancelEdit() = _state.update { it.copy(edit = null) }

    fun saveEdit() {
        val e = _state.value.edit ?: return
        viewModelScope.launch {
            val s = session ?: run { _state.update { it.copy(error = "未连接") }; return@launch }
            try {
                val bytes = e.content.toByteArray(Charsets.UTF_8)
                val tmp = "${e.path}.yuy-tmp"
                withContext(Dispatchers.IO) {
                    s.upload(tmp, ByteArrayInputStream(bytes), bytes.size.toLong()) { _, _ -> true }
                    try {
                        s.rename(tmp, e.path)
                    } catch (_: Throwable) {
                        runCatching { s.delete(e.path) }
                        s.rename(tmp, e.path)
                    }
                }
                val size = withContext(Dispatchers.IO) { s.stat(e.path).size }
                if (size != bytes.size.toLong()) {
                    _state.update { it.copy(error = "保存后校验失败：服务器 ${size} 字节 ≠ 本地 ${bytes.size} 字节") }
                    return@launch
                }
                _state.update { it.copy(edit = null, message = "已保存 ${e.path.substringAfterLast('/')}") }
                loadDir(_state.value.path)
            } catch (ex: Throwable) {
                _state.update { it.copy(error = errText(ex), errorDetail = errDetail(ex)) }
            }
        }
    }

    // ---- upload ----
    fun planUpload(uri: Uri): UploadPlan? {
        val name = queryName(uri) ?: return null
        val target = SftpFormat.joinPath(_state.value.path, name)
        return UploadPlan(name = name, targetPath = target, exists = all.any { it.name == name })
    }

    fun enqueueUpload(uri: Uri, name: String) {
        val target = SftpFormat.joinPath(_state.value.path, name)
        transferManager.enqueueUpload(connectionId, target, uri)
    }

    // ---- download ----
    fun enqueueDownload(entry: SftpEntry, uri: Uri) {
        transferManager.enqueueDownload(connectionId, entry.path, uri)
    }

    /** Batch download of selected files into a SAF tree (directory). */
    fun downloadSelectedToTree(treeUri: Uri) {
        val targets = all.filter { it.path in _state.value.selection }
        if (targets.isEmpty()) return
        viewModelScope.launch {
            var created = 0
            for (t in targets) {
                val docUri = withContext(Dispatchers.IO) {
                    runCatching {
                        DocumentsContract.createDocument(
                            appContext.contentResolver, treeUri, "application/octet-stream", t.name,
                        )
                    }.getOrNull()
                }
                if (docUri != null) {
                    transferManager.enqueueDownload(connectionId, t.path, docUri)
                    created++
                }
            }
            _state.update { it.copy(selection = emptySet(), message = if (created > 0) "已加入下载队列：$created 个文件" else "未能创建目标文件") }
        }
    }

    /** Download a file to app cache for sharing via FileProvider. */
    fun shareEntry(entry: SftpEntry) {
        viewModelScope.launch {
            val s = session ?: return@launch
            try {
                val dir = File(appContext.cacheDir, "share").apply { mkdirs() }
                val file = File(dir, entry.name)
                withContext(Dispatchers.IO) {
                    file.outputStream().use { out -> s.download(entry.path, out) { _, _ -> true } }
                }
                _state.update { it.copy(sharePath = file.absolutePath) }
            } catch (e: Throwable) {
                _state.update { it.copy(error = errText(e), errorDetail = errDetail(e)) }
            }
        }
    }
    fun consumeShare() = _state.update { it.copy(sharePath = null) }

    fun dismissError() = _state.update { it.copy(error = null, errorDetail = null) }
    fun clearMessage() = _state.update { it.copy(message = null) }

    // ---- transfers / host key ----
    fun cancelTransfer(id: Long) = transferManager.cancel(id)
    fun retryTransfer(id: Long) = transferManager.retry(id)
    fun removeTransfer(id: Long) = transferManager.remove(id)
    fun answerHostKey(accept: Boolean) = sftpManager.answerHostKey(accept)

    // ---- helpers ----
    private fun runSimple(label: String, block: (SftpSession) -> Unit) {
        val s = session
        if (s == null) {
            _state.update { it.copy(error = "未连接") }
            return
        }
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) { block(s) }
                _state.update { it.copy(message = "$label 完成") }
                loadDir(_state.value.path)
            } catch (e: Throwable) {
                _state.update { it.copy(error = errText(e), errorDetail = errDetail(e)) }
            }
        }
    }

    private fun queryName(uri: Uri): String? {
        var name: String? = null
        runCatching {
            appContext.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) {
                    val i = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (i >= 0) name = c.getString(i)
                }
            }
        }
        return name
    }

    private fun errText(e: Throwable): String =
        (e as? SftpException)?.message ?: e.message ?: e.javaClass.simpleName

    private fun errDetail(e: Throwable): String =
        "${e.javaClass.simpleName}: ${e.message ?: ""}"

    private companion object {
        const val MAX_EDIT_BYTES = 2L * 1024 * 1024
    }
}
