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
import com.yuy.ssh.session.TransferState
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

/** 6D 双栏：第二栏（右栏）的状态。 */
data class SftpPane(
    val path: String = "/",
    val entries: List<SftpEntry> = emptyList(),
    val loading: Boolean = false,
    val selection: Set<String> = emptySet(),
    val error: String? = null,
)

/** 6D.1：SAF 本地栏状态。 */
data class LocalPane(
    val treeUri: String? = null,
    val dirUri: String = "",
    val dirName: String = "",
    val entries: List<LocalEntry> = emptyList(),
    val loading: Boolean = false,
    val selection: Set<String> = emptySet(),
    val error: String? = null,
)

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
    /** 6D：双栏模式（同一连接两个目录，可互相复制/移动文件）。 */
    val dual: Boolean = false,
    val second: SftpPane = SftpPane(),
    /** 双栏复制/移动进行中的提示（null = 空闲）。 */
    val busy: String? = null,
    /** 6D.1：右栏切到本机（SAF 目录）。 */
    val localMode: Boolean = false,
    val local: LocalPane = LocalPane(),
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
    private var secondAll: List<SftpEntry> = emptyList()
    private val localStack = ArrayDeque<Pair<String, String>>()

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

    // ---- 6D 双栏 ----
    fun toggleDual() {
        val cur = _state.value
        if (cur.dual) {
            _state.update { it.copy(dual = false, second = SftpPane(), busy = null) }
        } else {
            val start = cur.path.ifBlank { cur.home }
            _state.update { it.copy(dual = true, second = SftpPane(path = start)) }
            loadSecond(start)
        }
    }

    private fun loadSecond(path: String) {
        viewModelScope.launch {
            val s = session
            if (s == null) {
                _state.update { it.copy(second = it.second.copy(error = "未连接", loading = false)) }
                return@launch
            }
            _state.update { it.copy(second = it.second.copy(path = path, loading = true, error = null)) }
            try {
                val list = withContext(Dispatchers.IO) { s.list(path) }
                secondAll = list
                val st = _state.value
                _state.update {
                    it.copy(
                        second = it.second.copy(
                            path = path,
                            loading = false,
                            entries = SftpFormat.filterAndSort(list, "", st.showHidden, st.sort, st.ascending),
                            selection = emptySet(),
                        )
                    )
                }
            } catch (e: Throwable) {
                _state.update { it.copy(second = it.second.copy(loading = false, error = errText(e))) }
            }
        }
    }

    fun secondNavigate(path: String) = loadSecond(path)
    fun secondUp() = loadSecond(SftpFormat.parentOf(_state.value.second.path))
    fun secondRefresh() = loadSecond(_state.value.second.path)
    fun secondOpen(e: SftpEntry) {
        if (e.isDir) loadSecond(e.path) else openForEdit(e)
    }
    fun secondToggleSelect(path: String) {
        _state.update {
            val sel = if (path in it.second.selection) it.second.selection - path else it.second.selection + path
            it.copy(second = it.second.copy(selection = sel))
        }
    }
    fun secondSelectAll() = _state.update { it.copy(second = it.second.copy(selection = it.second.entries.map { e -> e.path }.toSet())) }
    fun secondClearSelection() = _state.update { it.copy(second = it.second.copy(selection = emptySet())) }

    /**
     * 把某一栏选中的文件复制/移动到另一栏当前目录（同一 SFTP 会话）。
     * 目录跳过并提示；目标同名自动改名 "name (1).ext"；完成后刷新两栏。
     */
    fun transferSelected(fromSecond: Boolean, move: Boolean) {
        val st = _state.value
        if (st.busy != null) return
        val s = session ?: run { _state.update { it.copy(error = "未连接") }; return }
        val srcEntries = if (fromSecond) st.second.entries else all
        val sel = if (fromSecond) st.second.selection else st.selection
        val picked = srcEntries.filter { it.path in sel }
        if (picked.isEmpty()) return
        val dstDir = if (fromSecond) st.path else st.second.path
        val dstNames = (if (fromSecond) all else secondAll).map { it.name }.toMutableSet()
        val verb = if (move) "移动" else "复制"
        viewModelScope.launch {
            _state.update { it.copy(busy = "正在$verb…", error = null) }
            var done = 0
            var skippedDirs = 0
            var failed: String? = null
            for (e in picked) {
                if (e.isDir) { skippedDirs++; continue }
                var finalName = e.name
                if (finalName in dstNames) finalName = SftpFormat.uniqueName(finalName, dstNames)
                try {
                    withContext(Dispatchers.IO) {
                        val buf = ByteArrayOutputStream()
                        s.download(e.path, buf) { _, _ -> true }
                        val bytes = buf.toByteArray()
                        val dest = SftpFormat.joinPath(dstDir, finalName)
                        s.upload(dest, ByteArrayInputStream(bytes), bytes.size.toLong()) { _, _ -> true }
                        val size = runCatching { s.stat(dest).size }.getOrNull()
                        if (size != null && size != bytes.size.toLong()) {
                            throw IllegalStateException("校验失败：服务器 $size 字节 ≠ 本地 ${bytes.size} 字节")
                        }
                        if (move) s.delete(e.path)
                    }
                    dstNames += finalName
                    done++
                } catch (ex: Throwable) {
                    failed = "${e.name}: ${errText(ex)}"
                    break
                }
            }
            val msg = buildString {
                append("已$verb $done 个文件 → $dstDir")
                if (skippedDirs > 0) append("（跳过 $skippedDirs 个目录）")
                if (failed != null) append("；中断：$failed")
            }
            _state.update {
                it.copy(
                    busy = null,
                    message = msg,
                    error = if (failed != null) "部分失败：$failed" else null,
                    selection = if (fromSecond) it.selection else emptySet(),
                    second = if (fromSecond) it.second.copy(selection = emptySet()) else it.second,
                )
            }
            loadDir(_state.value.path)
            if (_state.value.dual) loadSecond(_state.value.second.path)
        }
    }

    // ---- 6D.1 本地栏（SAF）：本地 ↔ 远端 复制/移动，复用传输队列 ----
    private fun loadLocal(dirUri: String, dirName: String) {
        viewModelScope.launch {
            val treeStr = _state.value.local.treeUri
            if (treeStr == null) return@launch
            _state.update { it.copy(local = it.local.copy(loading = true, error = null, dirUri = dirUri, dirName = dirName)) }
            try {
                val list = withContext(Dispatchers.IO) {
                    LocalBrowser.list(appContext.contentResolver, Uri.parse(treeStr), Uri.parse(dirUri))
                }
                _state.update { it.copy(local = it.local.copy(loading = false, entries = list, selection = emptySet())) }
            } catch (e: Throwable) {
                _state.update { it.copy(local = it.local.copy(loading = false, error = errText(e))) }
            }
        }
    }

    fun setLocalTree(uri: Uri) {
        val root = LocalBrowser.rootDocUri(uri)
        val name = runCatching { LocalBrowser.displayName(appContext.contentResolver, root) }.getOrNull().orEmpty().ifBlank { "本机" }
        localStack.clear()
        localStack.addLast(root.toString() to name)
        _state.update {
            it.copy(localMode = true, local = LocalPane(treeUri = uri.toString(), dirUri = root.toString(), dirName = name))
        }
        loadLocal(root.toString(), name)
    }

    fun setLocalMode(local: Boolean) = _state.update { it.copy(localMode = local) }
    fun localRefresh() = loadLocal(_state.value.local.dirUri, _state.value.local.dirName)

    fun localNavigate(e: LocalEntry) {
        if (!e.isDir) return
        localStack.addLast(e.uri to e.name)
        loadLocal(e.uri, e.name)
    }

    fun localUp() {
        if (localStack.size <= 1) return
        localStack.removeLast()
        val (u, n) = localStack.last()
        loadLocal(u, n)
    }

    fun localToggleSelect(uri: String) {
        _state.update {
            val sel = if (uri in it.local.selection) it.local.selection - uri else it.local.selection + uri
            it.copy(local = it.local.copy(selection = sel))
        }
    }
    fun localSelectAll() = _state.update { it.copy(local = it.local.copy(selection = it.local.entries.map { e -> e.uri }.toSet())) }
    fun localClearSelection() = _state.update { it.copy(local = it.local.copy(selection = emptySet())) }

    /** 本机选中文件 → 远端左栏当前目录（上传走传输队列；移动 = 上传成功后删本机文档）。 */
    fun transferLocalToRemote(move: Boolean) {
        val st = _state.value
        if (st.local.treeUri == null) { _state.update { it.copy(error = "先选择本机目录") }; return }
        val picked = st.local.entries.filter { it.uri in st.local.selection }
        if (picked.isEmpty()) return
        val files = picked.filter { !it.isDir }
        val dirs = picked.size - files.size
        val remoteDir = st.path
        val taken = all.map { it.name }.toMutableSet()
        var queued = 0
        for (f in files) {
            var finalName = f.name
            if (finalName in taken) finalName = SftpFormat.uniqueName(finalName, taken)
            taken += finalName
            val dest = SftpFormat.joinPath(remoteDir, finalName)
            val localUri = Uri.parse(f.uri)
            transferManager.enqueueUpload(connectionId, dest, localUri) { result ->
                if (result == TransferState.DONE) {
                    if (move) LocalBrowser.delete(appContext.contentResolver, localUri)
                    viewModelScope.launch {
                        if (_state.value.path == remoteDir) loadDir(remoteDir)
                        if (_state.value.localMode) localRefresh()
                    }
                }
            }
            queued++
        }
        _state.update {
            it.copy(
                local = it.local.copy(selection = emptySet()),
                message = buildString {
                    append(if (move) "已加入移动队列 $queued 个文件（上传后删本机） → $remoteDir" else "已加入上传队列 $queued 个文件 → $remoteDir")
                    if (dirs > 0) append("（跳过 $dirs 个目录）")
                },
            )
        }
    }

    /** 远端左栏选中文件 → 本机当前目录（在 SAF 目录里建文档后走下载队列；移动 = 下载成功后删远端）。 */
    fun transferRemoteToLocal(move: Boolean) {
        val st = _state.value
        val local = st.local
        val tree = local.treeUri?.let { Uri.parse(it) } ?: run { _state.update { it.copy(error = "先选择本机目录") }; return }
        val dirUri = Uri.parse(local.dirUri)
        val selectedEntries = all.filter { it.path in st.selection }
        val files = selectedEntries.filter { !it.isDir }
        val dirs = selectedEntries.size - files.size
        if (files.isEmpty() && dirs == 0) return
        val remoteDir = st.path
        val localDirName = local.dirName
        viewModelScope.launch {
            val taken = local.entries.map { it.name }.toMutableSet()
            var queued = 0
            var failed = 0
            for (e in files) {
                var finalName = e.name
                if (finalName in taken) finalName = SftpFormat.uniqueName(finalName, taken)
                taken += finalName
                val doc = withContext(Dispatchers.IO) {
                    LocalBrowser.createDocument(appContext.contentResolver, tree, dirUri, finalName)
                }
                if (doc == null) { failed++; continue }
                transferManager.enqueueDownload(connectionId, e.path, doc) { result ->
                    if (result == TransferState.DONE) {
                        viewModelScope.launch {
                            if (move) {
                                val s = session
                                if (s != null) withContext(Dispatchers.IO) { runCatching { s.delete(e.path) } }
                                if (_state.value.path == remoteDir) loadDir(remoteDir)
                            }
                            if (_state.value.localMode) localRefresh()
                        }
                    }
                }
                queued++
            }
            _state.update {
                it.copy(
                    selection = emptySet(),
                    message = buildString {
                        append(if (move) "已加入移动队列 $queued 个文件（下载后删远端） → 本机 $localDirName" else "已加入下载队列 $queued 个文件 → 本机 $localDirName")
                        if (dirs > 0) append("（跳过 $dirs 个目录）")
                        if (failed > 0) append("；$failed 个创建失败")
                    },
                )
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
