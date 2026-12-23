package com.yuy.ssh.ui.sftp

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.InsertDriveFile
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderZip
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.yuy.ssh.session.TransferDirection
import com.yuy.ssh.session.TransferState
import com.yuy.ssh.session.TransferUi
import com.yuy.ssh.ssh.SftpEntry
import com.yuy.ssh.ui.terminal.HostKeyPrompt
import java.io.File

/** Callback bundle so [SftpContent] stays stateless (used by screenshot tests). */
data class SftpActions(
    val onBack: () -> Unit = {},
    val refresh: () -> Unit = {},
    val onQuery: (String) -> Unit = {},
    val toggleHidden: () -> Unit = {},
    val setSort: (SftpSort) -> Unit = {},
    val navigateTo: (String) -> Unit = {},
    val up: () -> Unit = {},
    val goHome: () -> Unit = {},
    val open: (SftpEntry) -> Unit = {},
    val toggleSelect: (String) -> Unit = {},
    val clearSelection: () -> Unit = {},
    val selectAll: () -> Unit = {},
    val onMkdir: () -> Unit = {},
    val onNewFile: () -> Unit = {},
    val onUpload: () -> Unit = {},
    val onRename: (SftpEntry) -> Unit = {},
    val onDeleteSelected: () -> Unit = {},
    val onChmod: (SftpEntry) -> Unit = {},
    val onDetail: (SftpEntry) -> Unit = {},
    val onDownload: (SftpEntry) -> Unit = {},
    val onShare: (SftpEntry) -> Unit = {},
    val onDownloadSelected: () -> Unit = {},
    val reconnect: () -> Unit = {},
    val dismissError: () -> Unit = {},
    val cancelTransfer: (Long) -> Unit = {},
    val retryTransfer: (Long) -> Unit = {},
    val removeTransfer: (Long) -> Unit = {},
    // 6D 双栏
    val toggleDual: () -> Unit = {},
    val secondNavigate: (String) -> Unit = {},
    val secondUp: () -> Unit = {},
    val secondRefresh: () -> Unit = {},
    val secondOpen: (SftpEntry) -> Unit = {},
    val secondToggleSelect: (String) -> Unit = {},
    val secondSelectAll: () -> Unit = {},
    val secondClearSelection: () -> Unit = {},
    val transferToOther: (fromSecond: Boolean, move: Boolean) -> Unit = { _, _ -> },
    // 6D.1 本地栏（SAF）
    val pickLocalTree: () -> Unit = {},
    val setLocalMode: (Boolean) -> Unit = {},
    val localNavigate: (LocalEntry) -> Unit = {},
    val localUp: () -> Unit = {},
    val localRefresh: () -> Unit = {},
    val localToggleSelect: (String) -> Unit = {},
    val localSelectAll: () -> Unit = {},
    val localClearSelection: () -> Unit = {},
    val transferLocalToRemote: (move: Boolean) -> Unit = {},
    val transferRemoteToLocal: (move: Boolean) -> Unit = {},
)

@Composable
fun SftpScreen(
    onBack: () -> Unit,
    viewModel: SftpViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val transfers by viewModel.transfers.collectAsStateWithLifecycle()
    val hostKey by viewModel.hostKeyPrompt.collectAsStateWithLifecycle()
    val ctx = androidx.compose.ui.platform.LocalContext.current

    var dialog by remember { mutableStateOf<SftpDialog?>(null) }
    var pendingUploadUri by remember { mutableStateOf<Uri?>(null) }
    var pendingDownloadEntry by remember { mutableStateOf<SftpEntry?>(null) }

    val uploadLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            runCatching { ctx.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
            val plan = viewModel.planUpload(uri)
            if (plan != null && plan.exists) {
                pendingUploadUri = uri
                dialog = SftpDialog.Overwrite(plan)
            } else if (plan != null) {
                viewModel.enqueueUpload(uri, plan.name)
            }
        }
    }
    val createDocLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        val e = pendingDownloadEntry
        if (uri != null && e != null) {
            runCatching {
                ctx.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
                )
            }
            viewModel.enqueueDownload(e, uri)
        }
        pendingDownloadEntry = null
    }
    val localTreeLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            runCatching {
                ctx.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
                )
            }
            viewModel.setLocalTree(uri)
        }
    }
    val treeLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            runCatching {
                ctx.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
                )
            }
            viewModel.downloadSelectedToTree(uri)
        }
    }

    // share intent once a file was downloaded to cache
    LaunchedEffect(state.sharePath) {
        val path = state.sharePath ?: return@LaunchedEffect
        val file = File(path)
        val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "application/octet-stream"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        runCatching { ctx.startActivity(Intent.createChooser(intent, "分享")) }
        viewModel.consumeShare()
    }

    val actions = SftpActions(
        onBack = onBack,
        refresh = viewModel::refresh,
        onQuery = viewModel::onQuery,
        toggleHidden = viewModel::toggleHidden,
        setSort = viewModel::setSort,
        navigateTo = viewModel::navigateTo,
        up = viewModel::up,
        goHome = viewModel::goHome,
        open = viewModel::open,
        toggleSelect = viewModel::toggleSelect,
        clearSelection = viewModel::clearSelection,
        selectAll = viewModel::selectAllVisible,
        onMkdir = { dialog = SftpDialog.Name("新建文件夹", "") { viewModel.mkdir(it) } },
        onNewFile = { dialog = SftpDialog.Name("新建文件", "") { viewModel.newFile(it) } },
        onUpload = { uploadLauncher.launch(arrayOf("*/*")) },
        onRename = { e -> dialog = SftpDialog.Name("重命名", e.name) { viewModel.rename(e, it) } },
        onDeleteSelected = { dialog = SftpDialog.DeleteConfirm },
        onChmod = { e -> dialog = SftpDialog.Chmod(e) },
        onDetail = { e -> viewModel.loadDetail(e) },
        onDownload = { e -> pendingDownloadEntry = e; createDocLauncher.launch(e.name) },
        onShare = { e -> viewModel.shareEntry(e) },
        onDownloadSelected = { treeLauncher.launch(null) },
        reconnect = viewModel::reconnect,
        dismissError = viewModel::dismissError,
        cancelTransfer = viewModel::cancelTransfer,
        retryTransfer = viewModel::retryTransfer,
        removeTransfer = viewModel::removeTransfer,
        toggleDual = viewModel::toggleDual,
        secondNavigate = viewModel::secondNavigate,
        secondUp = viewModel::secondUp,
        secondRefresh = viewModel::secondRefresh,
        secondOpen = viewModel::secondOpen,
        secondToggleSelect = viewModel::secondToggleSelect,
        secondSelectAll = viewModel::secondSelectAll,
        secondClearSelection = viewModel::secondClearSelection,
        transferToOther = viewModel::transferSelected,
        pickLocalTree = { localTreeLauncher.launch(null) },
        setLocalMode = viewModel::setLocalMode,
        localNavigate = viewModel::localNavigate,
        localUp = viewModel::localUp,
        localRefresh = viewModel::localRefresh,
        localToggleSelect = viewModel::localToggleSelect,
        localSelectAll = viewModel::localSelectAll,
        localClearSelection = viewModel::localClearSelection,
        transferLocalToRemote = viewModel::transferLocalToRemote,
        transferRemoteToLocal = viewModel::transferRemoteToLocal,
    )

    if (state.dual) {
        SftpDualContent(state = state, transfers = transfers, actions = actions)
    } else {
        SftpContent(state = state, transfers = transfers, actions = actions)
    }

    // ---- dialogs ----
    when (val d = dialog) {
        is SftpDialog.Name -> NameInputDialog(d.title, d.initial, onDismiss = { dialog = null }) { name ->
            d.onConfirm(name); dialog = null
        }
        is SftpDialog.Chmod -> ChmodDialog(d.entry, onDismiss = { dialog = null }) { mode ->
            viewModel.chmod(d.entry, mode); dialog = null
        }
        SftpDialog.DeleteConfirm -> DeleteConfirmDialog(
            count = state.selection.size,
            onDismiss = { dialog = null },
            onConfirm = { viewModel.deleteSelected(); dialog = null },
        )
        is SftpDialog.Overwrite -> OverwriteDialog(
            plan = d.plan,
            onOverwrite = { pendingUploadUri?.let { viewModel.enqueueUpload(it, d.plan.name) }; pendingUploadUri = null; dialog = null },
            onRename = {
                val renamed = renamedCopy(d.plan.name)
                pendingUploadUri?.let { viewModel.enqueueUpload(it, renamed) }
                pendingUploadUri = null; dialog = null
            },
            onSkip = { pendingUploadUri = null; dialog = null },
        )
        null -> Unit
    }

    state.detail?.let { d -> DetailDialog(d, onDismiss = viewModel::clearDetail) }
    state.edit?.let { e ->
        EditorDialog(
            edit = e,
            onChange = viewModel::updateEdit,
            onSave = viewModel::saveEdit,
            onDiscard = viewModel::cancelEdit,
        )
    }
    hostKey?.let { p ->
        SftpHostKeyDialog(p, onAccept = { viewModel.answerHostKey(true) }, onReject = { viewModel.answerHostKey(false) })
    }
}

private sealed interface SftpDialog {
    data class Name(val title: String, val initial: String = "", val onConfirm: (String) -> Unit) : SftpDialog
    data class Chmod(val entry: SftpEntry) : SftpDialog
    data object DeleteConfirm : SftpDialog
    data class Overwrite(val plan: UploadPlan) : SftpDialog
}

private fun renamedCopy(name: String): String {
    val idx = name.lastIndexOf('.')
    return if (idx > 0) name.substring(0, idx) + " (1)" + name.substring(idx) else "$name (1)"
}

// ---------------------------------------------------------------------------
// Stateless content
// ---------------------------------------------------------------------------

@Composable
fun SftpContent(
    state: SftpUiState,
    transfers: List<TransferUi>,
    hostKeyPrompt: Any? = null,
    actions: SftpActions = SftpActions(),
) {
    var searchOpen by remember { mutableStateOf(state.query.isNotEmpty()) }
    var sortMenu by remember { mutableStateOf(false) }
    var moreMenu by remember { mutableStateOf(false) }
    var actionFor by remember { mutableStateOf<SftpEntry?>(null) }
    var showTasks by remember { mutableStateOf(false) }

    Column(modifier = Modifier.fillMaxSize()) {
        // header: back + breadcrumbs + refresh/search/menu
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 4.dp, end = 4.dp, top = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = actions.onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
            }
            Row(
                modifier = Modifier.weight(1f).horizontalScroll(rememberScrollState()),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val crumbs = SftpFormat.breadcrumbs(state.path)
                crumbs.forEachIndexed { i, (label, full) ->
                    TextButton(onClick = { actions.navigateTo(full) }, contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 6.dp)) {
                        Text(label, maxLines = 1, style = MaterialTheme.typography.labelLarge)
                    }
                    // separator only between crumbs (was: a duplicate "/" after the root crumb)
                    if (i < crumbs.lastIndex) {
                        Text("›", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            IconButton(onClick = actions.refresh) { Icon(Icons.Filled.Refresh, contentDescription = "刷新") }
            IconButton(onClick = { searchOpen = !searchOpen }) { Icon(Icons.Filled.Search, contentDescription = "搜索") }
            IconButton(onClick = { moreMenu = true }) { Icon(Icons.Filled.MoreVert, contentDescription = "更多") }
            DropdownMenu(expanded = moreMenu, onDismissRequest = { moreMenu = false }) {
                DropdownMenuItem(text = { Text("新建文件夹") }, onClick = { moreMenu = false; actions.onMkdir() })
                DropdownMenuItem(text = { Text("新建文件") }, onClick = { moreMenu = false; actions.onNewFile() })
                DropdownMenuItem(text = { Text("上传文件…") }, onClick = { moreMenu = false; actions.onUpload() })
                DropdownMenuItem(text = { Text("回到主目录") }, onClick = { moreMenu = false; actions.goHome() })
                DropdownMenuItem(text = { Text("上一级") }, onClick = { moreMenu = false; actions.up() })
                DropdownMenuItem(text = { Text("排序：名称") }, onClick = { moreMenu = false; actions.setSort(SftpSort.NAME) })
                DropdownMenuItem(text = { Text("排序：大小") }, onClick = { moreMenu = false; actions.setSort(SftpSort.SIZE) })
                DropdownMenuItem(text = { Text("排序：时间") }, onClick = { moreMenu = false; actions.setSort(SftpSort.TIME) })
                DropdownMenuItem(text = { Text("双栏模式（左右互传）") }, onClick = { moreMenu = false; actions.toggleDual() })
            }
        }

        if (searchOpen) {
            OutlinedTextField(
                value = state.query,
                onValueChange = actions.onQuery,
                label = { Text("在 ${state.path} 中搜索") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
            )
        }

        if (state.selection.isNotEmpty()) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("已选 ${state.selection.size} 项", modifier = Modifier.weight(1f), style = MaterialTheme.typography.labelLarge)
                TextButton(onClick = actions.selectAll) { Text("全选") }
                TextButton(onClick = actions.onDownloadSelected) { Text("下载") }
                TextButton(onClick = actions.onDeleteSelected) { Text("删除") }
                TextButton(onClick = actions.clearSelection) { Text("取消") }
            }
        } else {
            Row(
                modifier = Modifier.padding(start = 12.dp, bottom = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                FilterChip(
                    selected = state.showHidden,
                    onClick = { actions.toggleHidden() },
                    label = { Text(if (state.showHidden) "显示隐藏文件 ✓" else "显示隐藏文件") },
                    leadingIcon = if (state.showHidden) {
                        { Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(18.dp)) }
                    } else null,
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "${state.entries.size} 项 · ${sortLabel(state)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        state.error?.let { msg ->
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(msg, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                TextButton(onClick = actions.dismissError) { Text("关闭") }
            }
        }
        state.message?.let {
            Text(it, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(horizontal = 12.dp))
        }
        if (state.loading) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        if (state.connecting) {
            Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(modifier = Modifier.height(18.dp).width(18.dp), strokeWidth = 2.dp)
                Spacer(Modifier.width(8.dp))
                Text("正在连接…", style = MaterialTheme.typography.bodySmall)
            }
        }
        if (!state.connected && !state.connecting && state.error != null) {
            TextButton(onClick = actions.reconnect) { Text("重试连接") }
        }

        LazyColumn(modifier = Modifier.weight(1f).fillMaxWidth()) {
            items(state.entries, key = { it.path }) { e ->
                SftpRow(
                    entry = e,
                    selecting = state.selection.isNotEmpty(),
                    selected = e.path in state.selection,
                    onToggleSelect = { actions.toggleSelect(e.path) },
                    onClick = { actions.open(e) },
                    onLongClick = { actionFor = e },
                )
            }
        }

        if (transfers.isNotEmpty()) {
            TransferBar(transfers = transfers, onOpen = { showTasks = true })
        }
    }

    actionFor?.let { e ->
        AlertDialog(
            onDismissRequest = { actionFor = null },
            title = { Text(e.name) },
            text = {
                Column {
                    TextButton(onClick = { actionFor = null; actions.onDetail(e) }) { Text("详情") }
                    if (!e.isDir) TextButton(onClick = { actionFor = null; actions.onDownload(e) }) { Text("下载…") }
                    if (!e.isDir) TextButton(onClick = { actionFor = null; actions.onShare(e) }) { Text("分享") }
                    TextButton(onClick = { actionFor = null; actions.onRename(e) }) { Text("重命名") }
                    TextButton(onClick = { actionFor = null; actions.onChmod(e) }) { Text("修改权限") }
                    TextButton(onClick = { actionFor = null; actions.toggleSelect(e.path) }) { Text("选择") }
                }
            },
            confirmButton = { TextButton(onClick = { actionFor = null }) { Text("关闭") } },
        )
    }

    if (showTasks) {
        TransferListDialog(
            transfers = transfers,
            onDismiss = { showTasks = false },
            onRetry = actions.retryTransfer,
            onCancel = actions.cancelTransfer,
        )
    }
}

private fun sortLabel(state: SftpUiState): String {
    val s = when (state.sort) {
        SftpSort.NAME -> "名称"
        SftpSort.SIZE -> "大小"
        SftpSort.TIME -> "时间"
    }
    return "排序 $s ${if (state.ascending) "↑" else "↓"}"
}

@Composable
private fun SftpRow(
    entry: SftpEntry,
    selecting: Boolean,
    selected: Boolean,
    onToggleSelect: () -> Unit,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (selecting) {
            Checkbox(checked = selected, onCheckedChange = { onToggleSelect() })
        }
        Icon(
            imageVector = iconFor(entry),
            contentDescription = null,
            tint = if (entry.isDir) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(entry.name + (if (entry.isSymlink) " →" else ""), maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium)
            Text(
                text = buildString {
                    if (!entry.isDir) append(SftpFormat.humanSize(entry.size)).append(" · ")
                    append(SftpFormat.formatTime(entry.modifiedAt))
                    if (entry.isSymlink) append(" · 软链接")
                },
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
        }
    }
}

private fun iconFor(e: SftpEntry) = when (SftpFormat.fileKind(e.name, e.isDir, e.isSymlink)) {
    SftpFileKind.DIR -> Icons.Filled.Folder
    SftpFileKind.IMAGE -> Icons.Filled.Image
    SftpFileKind.ARCHIVE -> Icons.Filled.FolderZip
    SftpFileKind.CODE -> Icons.Filled.Code
    SftpFileKind.TEXT, SftpFileKind.OTHER -> Icons.AutoMirrored.Filled.InsertDriveFile
}

@Composable
private fun TransferBar(transfers: List<TransferUi>, onOpen: () -> Unit) {
    val active = transfers.lastOrNull { it.state == TransferState.RUNNING }
        ?: transfers.lastOrNull { it.state == TransferState.QUEUED }
        ?: transfers.lastOrNull()
    if (active == null) return
    Column(modifier = Modifier.fillMaxWidth().clickable(onClick = onOpen).padding(horizontal = 12.dp, vertical = 6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = (if (active.direction == TransferDirection.UPLOAD) "↑ " else "↓ ") + active.name,
                modifier = Modifier.weight(1f),
                maxLines = 1, overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.labelMedium,
            )
            Text(
                text = when (active.state) {
                    TransferState.RUNNING -> "${SftpFormat.humanSize(active.transferredBytes)} / ${SftpFormat.humanSize(active.totalBytes)}"
                    TransferState.DONE -> "完成"
                    TransferState.FAILED -> "失败"
                    TransferState.CANCELED -> "已取消"
                    TransferState.QUEUED -> "排队中"
                    TransferState.INTERRUPTED -> "已中断，可重试"
                },
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (active.state == TransferState.RUNNING) {
            val frac = if (active.totalBytes > 0) (active.transferredBytes.toFloat() / active.totalBytes) else 0f
            LinearProgressIndicator(progress = { frac.coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun TransferListDialog(
    transfers: List<TransferUi>,
    onDismiss: () -> Unit,
    onRetry: (Long) -> Unit = {},
    onCancel: (Long) -> Unit = {},
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("传输任务") },
        text = {
            if (transfers.isEmpty()) {
                Text("暂无任务")
            } else {
                Column(modifier = Modifier.heightIn(max = 320.dp).verticalScroll(rememberScrollState())) {
                    transfers.forEach { t ->
                        Column(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                            Text(t.name, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall)
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    "${t.state} · ${SftpFormat.humanSize(t.transferredBytes)}/${SftpFormat.humanSize(t.totalBytes)}" +
                                        (t.error?.let { " · $it" } ?: ""),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.weight(1f),
                                )
                                if (t.state == TransferState.RUNNING || t.state == TransferState.QUEUED) {
                                    TextButton(onClick = { onCancel(t.id) }) { Text("取消") }
                                } else if (t.state == TransferState.FAILED || t.state == TransferState.CANCELED ||
                                    t.state == TransferState.INTERRUPTED
                                ) {
                                    TextButton(onClick = { onRetry(t.id) }) { Text("重试") }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("关闭") } },
    )
}

// ---- simple dialogs ----

@Composable
private fun NameInputDialog(title: String, initial: String, onDismiss: () -> Unit, onConfirm: (String) -> Unit) {
    var name by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { OutlinedTextField(value = name, onValueChange = { name = it }, singleLine = true, label = { Text("名称") }, modifier = Modifier.fillMaxWidth()) },
        confirmButton = { TextButton(onClick = { if (name.isNotBlank()) onConfirm(name.trim()) }) { Text("确定") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
    )
}

@Composable
private fun DeleteConfirmDialog(count: Int, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("删除确认") },
        text = { Text("确定删除所选的 $count 项？此操作不可撤销。") },
        confirmButton = { TextButton(onClick = onConfirm) { Text("删除", color = MaterialTheme.colorScheme.error) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
    )
}

@Composable
private fun ChmodDialog(entry: SftpEntry, onDismiss: () -> Unit, onConfirm: (Int) -> Unit) {
    var octal by remember { mutableStateOf(SftpFormat.octal(entry.permissions).takeLast(3)) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("修改权限") },
        text = {
            Column {
                Text(entry.name, style = MaterialTheme.typography.bodySmall)
                OutlinedTextField(
                    value = octal,
                    onValueChange = { octal = it.filter { c -> c in '0'..'7' }.take(3) },
                    singleLine = true, label = { Text("八进制权限（如 644）") }, modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val v = octal.toIntOrNull(8)
                if (v != null) onConfirm(v)
            }) { Text("确定") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
    )
}

@Composable
private fun DetailDialog(entry: SftpEntry, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("详情") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("名称：${entry.name}")
                Text("路径：${entry.path}")
                Text("类型：${if (entry.isDir) "目录" else "文件"}${if (entry.isSymlink) "（软链接）" else ""}")
                Text("大小：${SftpFormat.humanSize(entry.size)} (${entry.size} 字节)")
                Text("修改时间：${SftpFormat.formatTime(entry.modifiedAt)}")
                Text("权限：${SftpFormat.rwx(entry.permissions, entry.isDir)} (0${SftpFormat.octal(entry.permissions).takeLast(3)})")
                Text("属主 uid/gid：${entry.ownerId}/${entry.groupId}")
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("关闭") } },
    )
}

@Composable
internal fun EditorDialog(
    edit: SftpEdit,
    onChange: (String) -> Unit,
    onSave: () -> Unit,
    onDiscard: () -> Unit,
    initialHighlight: Boolean? = null,
) {
    var confirmDiscard by remember { mutableStateOf(false) }
    val lang = remember(edit.path) { CodeHighlight.langFor(edit.path.substringAfterLast('/')) }
    val tooLarge = CodeHighlight.isTooLarge(edit.content)
    var highlightOn by remember(edit.path) { mutableStateOf(initialHighlight ?: (lang != null)) }
    val effective = lang != null && highlightOn && !tooLarge
    val spans = remember(edit.content, effective, lang) {
        if (effective) CodeHighlight.spans(edit.content, lang!!) else emptyList()
    }
    val cs = MaterialTheme.colorScheme
    val colors = remember(cs.primary, cs.tertiary, cs.onSurfaceVariant, cs.secondary) {
        HighlightColors(keyword = cs.primary, string = cs.tertiary, comment = cs.onSurfaceVariant, number = cs.secondary, key = cs.primary)
    }
    val transformation = remember(spans, colors) { HighlightTransformation(spans, colors) }
    AlertDialog(
        onDismissRequest = { if (edit.modified) confirmDiscard = true else onDiscard() },
        title = { Text(edit.path.substringAfterLast('/') + (if (edit.modified) " *" else "")) },
        text = {
            Column {
                if (lang != null) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            if (tooLarge) "语法高亮已关闭（大文件 > 500KB）" else "语法高亮 · ${lang.label}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f),
                        )
                        if (!tooLarge) {
                            Text(if (highlightOn) "开" else "关", style = MaterialTheme.typography.labelSmall)
                            Spacer(Modifier.width(4.dp))
                            Switch(checked = highlightOn, onCheckedChange = { highlightOn = it })
                        }
                    }
                }
                OutlinedTextField(
                    value = edit.content,
                    onValueChange = onChange,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 120.dp, max = 320.dp),
                    textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                    visualTransformation = if (effective) transformation else VisualTransformation.None,
                )
            }
        },
        confirmButton = { TextButton(onClick = onSave) { Text("保存") } },
        dismissButton = { TextButton(onClick = { if (edit.modified) confirmDiscard = true else onDiscard() }) { Text("取消") } },
    )
    if (confirmDiscard) {
        AlertDialog(
            onDismissRequest = { confirmDiscard = false },
            title = { Text("放弃修改？") },
            text = { Text("有未保存的修改，确定放弃？") },
            confirmButton = { TextButton(onClick = { confirmDiscard = false; onDiscard() }) { Text("放弃") } },
            dismissButton = { TextButton(onClick = { confirmDiscard = false }) { Text("继续编辑") } },
        )
    }
}

@Composable
private fun OverwriteDialog(plan: UploadPlan, onOverwrite: () -> Unit, onRename: () -> Unit, onSkip: () -> Unit) {
    AlertDialog(
        onDismissRequest = onSkip,
        title = { Text("文件已存在") },
        text = { Text("「${plan.name}」已存在，如何处理？") },
        confirmButton = { TextButton(onClick = onOverwrite) { Text("覆盖") } },
        dismissButton = {
            Row {
                TextButton(onClick = onRename) { Text("改名保存") }
                TextButton(onClick = onSkip) { Text("跳过") }
            }
        },
    )
}

@Composable
private fun SftpHostKeyDialog(prompt: HostKeyPrompt, onAccept: () -> Unit, onReject: () -> Unit) {
    val changed = prompt.existing != null
    AlertDialog(
        onDismissRequest = onReject,
        title = { Text(if (changed) "⚠ 主机指纹已变更" else "确认主机指纹") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("${prompt.info.host}:${prompt.info.port} (${prompt.info.keyType})")
                Text(prompt.info.sha256Fingerprint, fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodySmall)
                Text(
                    if (changed) "指纹与记录不一致，可能存在中间人攻击。除非确认服务器重装，否则请拒绝。"
                    else "首次连接此主机，请核对上面的指纹后再决定是否信任。",
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        },
        confirmButton = { TextButton(onClick = onAccept) { Text(if (changed) "仍然信任" else "信任并继续") } },
        dismissButton = { TextButton(onClick = onReject) { Text("拒绝") } },
    )
}

// ---------------------------------------------------------------------------
// 6D 双栏：同一连接两个目录，左右互传（复制 / 移动）
// ---------------------------------------------------------------------------

@Composable
fun SftpDualContent(
    state: SftpUiState,
    transfers: List<TransferUi> = emptyList(),
    actions: SftpActions = SftpActions(),
) {
    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 4.dp, end = 8.dp, top = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = actions.onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
            }
            Text("SFTP · 双栏", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            IconButton(onClick = actions.refresh) { Icon(Icons.Filled.Refresh, contentDescription = "刷新") }
            TextButton(onClick = actions.toggleDual) { Text("单栏") }
        }
        var showTasks by remember { mutableStateOf(false) }
        TransferBar(transfers = transfers, onOpen = { showTasks = true })
        state.error?.let { msg ->
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(msg, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                TextButton(onClick = actions.dismissError) { Text("关闭") }
            }
        }
        state.message?.let {
            Text(it, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(horizontal = 12.dp))
        }
        state.busy?.let { b ->
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                Spacer(Modifier.width(8.dp))
                Text(b, style = MaterialTheme.typography.bodySmall)
            }
        }
        if (!state.connected && !state.connecting && state.error != null) {
            TextButton(onClick = actions.reconnect) { Text("重试连接") }
        }
        Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
            DualPane(
                path = state.path,
                entries = state.entries,
                selection = state.selection,
                loading = state.loading || state.connecting,
                onUp = actions.up,
                onRefresh = actions.refresh,
                onOpen = actions.open,
                onToggleSelect = actions.toggleSelect,
                onSelectAll = actions.selectAll,
                onClearSelection = actions.clearSelection,
                onCopy = { if (state.localMode) actions.transferRemoteToLocal(false) else actions.transferToOther(false, false) },
                onMove = { if (state.localMode) actions.transferRemoteToLocal(true) else actions.transferToOther(false, true) },
                copyLabel = if (state.localMode) "复制到本机→" else "复制→",
                moveLabel = if (state.localMode) "移动到本机→" else "移动→",
                modifier = Modifier.weight(1f),
            )
            Box(modifier = Modifier.width(1.dp).fillMaxHeight().background(MaterialTheme.colorScheme.outlineVariant))
            if (state.localMode) {
                LocalDualPane(
                    local = state.local,
                    onPick = actions.pickLocalTree,
                    onUp = actions.localUp,
                    onRefresh = actions.localRefresh,
                    onOpenDir = actions.localNavigate,
                    onToggleSelect = actions.localToggleSelect,
                    onSelectAll = actions.localSelectAll,
                    onClearSelection = actions.localClearSelection,
                    onCopy = { actions.transferLocalToRemote(false) },
                    onMove = { actions.transferLocalToRemote(true) },
                    onBackToRemote = { actions.setLocalMode(false) },
                    modifier = Modifier.weight(1f),
                )
            } else {
                DualPane(
                    path = state.second.path,
                    entries = state.second.entries,
                    selection = state.second.selection,
                    loading = state.second.loading,
                    onUp = actions.secondUp,
                    onRefresh = actions.secondRefresh,
                    onOpen = actions.secondOpen,
                    onToggleSelect = actions.secondToggleSelect,
                    onSelectAll = actions.secondSelectAll,
                    onClearSelection = actions.secondClearSelection,
                    onCopy = { actions.transferToOther(true, false) },
                    onMove = { actions.transferToOther(true, true) },
                    extraLabel = "本机",
                    onExtra = { if (state.local.treeUri == null) actions.pickLocalTree() else actions.setLocalMode(true) },
                    modifier = Modifier.weight(1f),
                )
            }
        }
        if (showTasks) {
            TransferListDialog(
                transfers = transfers,
                onDismiss = { showTasks = false },
                onRetry = actions.retryTransfer,
                onCancel = actions.cancelTransfer,
            )
        }
    }
}

/** 双栏窄列：深路径只显示末尾，保证能区分两栏目录。 */
internal fun shortPath(path: String, max: Int = 16): String =
    if (path.length <= max) path else "…" + path.takeLast(max - 1)

@Composable
private fun DualPane(
    path: String,
    entries: List<SftpEntry>,
    selection: Set<String>,
    loading: Boolean,
    onUp: () -> Unit,
    onRefresh: () -> Unit,
    onOpen: (SftpEntry) -> Unit,
    onToggleSelect: (String) -> Unit,
    onSelectAll: () -> Unit,
    onClearSelection: () -> Unit,
    onCopy: () -> Unit,
    onMove: () -> Unit,
    modifier: Modifier = Modifier,
    copyLabel: String = "复制→",
    moveLabel: String = "移动→",
    extraLabel: String? = null,
    onExtra: (() -> Unit)? = null,
) {
    Column(modifier = modifier.fillMaxHeight()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextButton(onClick = onUp, contentPadding = PaddingValues(horizontal = 6.dp)) { Text("↑") }
            Text(
                shortPath(path),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.labelMedium,
                fontFamily = FontFamily.Monospace,
                modifier = Modifier.weight(1f),
            )
            if (extraLabel != null && onExtra != null) {
                TextButton(onClick = onExtra, contentPadding = PaddingValues(horizontal = 4.dp)) {
                    Text(extraLabel, style = MaterialTheme.typography.labelSmall)
                }
            }
            IconButton(onClick = onRefresh, modifier = Modifier.size(34.dp)) {
                Icon(Icons.Filled.Refresh, contentDescription = "刷新", modifier = Modifier.size(18.dp))
            }
        }
        if (selection.isNotEmpty()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("已选 ${selection.size}", style = MaterialTheme.typography.labelSmall, modifier = Modifier.weight(1f))
                TextButton(onClick = onSelectAll, contentPadding = PaddingValues(horizontal = 4.dp)) { Text("全选", style = MaterialTheme.typography.labelSmall) }
                TextButton(onClick = onClearSelection, contentPadding = PaddingValues(horizontal = 4.dp)) { Text("取消", style = MaterialTheme.typography.labelSmall) }
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = onCopy, contentPadding = PaddingValues(horizontal = 4.dp)) { Text(copyLabel, style = MaterialTheme.typography.labelSmall) }
                TextButton(onClick = onMove, contentPadding = PaddingValues(horizontal = 4.dp)) { Text(moveLabel, style = MaterialTheme.typography.labelSmall) }
            }
        }
        if (loading) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        if (entries.isEmpty() && !loading) {
            Text(
                "（空目录）",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(12.dp),
            )
        }
        LazyColumn(modifier = Modifier.weight(1f).fillMaxWidth()) {
            items(entries, key = { it.path }) { e ->
                SftpRow(
                    entry = e,
                    selecting = true,
                    selected = e.path in selection,
                    onToggleSelect = { onToggleSelect(e.path) },
                    onClick = { onOpen(e) },
                    onLongClick = { onToggleSelect(e.path) },
                )
            }
        }
    }
}

// ---------------------------------------------------------------------------
// 6D.1 本地栏（SAF）：本机目录浏览 + 与远端左栏互传
// ---------------------------------------------------------------------------

@Composable
private fun LocalDualPane(
    local: LocalPane,
    onPick: () -> Unit,
    onUp: () -> Unit,
    onRefresh: () -> Unit,
    onOpenDir: (LocalEntry) -> Unit,
    onToggleSelect: (String) -> Unit,
    onSelectAll: () -> Unit,
    onClearSelection: () -> Unit,
    onCopy: () -> Unit,
    onMove: () -> Unit,
    onBackToRemote: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxHeight()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextButton(onClick = onUp, contentPadding = PaddingValues(horizontal = 6.dp)) { Text("↑") }
            Text(
                shortPath(local.dirName.ifBlank { "未选择" }, 12),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.labelMedium,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = onBackToRemote, contentPadding = PaddingValues(horizontal = 4.dp)) {
                Text("远端", style = MaterialTheme.typography.labelSmall)
            }
            IconButton(onClick = onRefresh, modifier = Modifier.size(34.dp)) {
                Icon(Icons.Filled.Refresh, contentDescription = "刷新本机", modifier = Modifier.size(18.dp))
            }
        }
        if (local.treeUri == null) {
            Column(
                modifier = Modifier.fillMaxSize().padding(12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Text("未选择本机目录", style = MaterialTheme.typography.bodySmall)
                Spacer(Modifier.height(8.dp))
                Button(onClick = onPick) { Text("选择本机目录…") }
            }
            return@Column
        }
        if (local.selection.isNotEmpty()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("已选 ${local.selection.size}", style = MaterialTheme.typography.labelSmall, modifier = Modifier.weight(1f))
                TextButton(onClick = onSelectAll, contentPadding = PaddingValues(horizontal = 4.dp)) { Text("全选", style = MaterialTheme.typography.labelSmall) }
                TextButton(onClick = onClearSelection, contentPadding = PaddingValues(horizontal = 4.dp)) { Text("取消", style = MaterialTheme.typography.labelSmall) }
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = onCopy, contentPadding = PaddingValues(horizontal = 4.dp)) { Text("复制→", style = MaterialTheme.typography.labelSmall) }
                TextButton(onClick = onMove, contentPadding = PaddingValues(horizontal = 4.dp)) { Text("移动→", style = MaterialTheme.typography.labelSmall) }
            }
        }
        if (local.loading) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        local.error?.let {
            Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(8.dp))
        }
        if (local.entries.isEmpty() && !local.loading) {
            Text(
                "（空目录）",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(12.dp),
            )
        }
        LazyColumn(modifier = Modifier.weight(1f).fillMaxWidth()) {
            items(local.entries, key = { it.uri }) { e ->
                val selected = e.uri in local.selection
                Row(
                    modifier = Modifier.fillMaxWidth().clickable {
                        if (e.isDir) onOpenDir(e) else onToggleSelect(e.uri)
                    }.padding(horizontal = 4.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(
                        checked = selected,
                        onCheckedChange = { onToggleSelect(e.uri) },
                        modifier = Modifier.size(36.dp),
                    )
                    Icon(
                        if (e.isDir) Icons.Filled.Folder else Icons.AutoMirrored.Filled.InsertDriveFile,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            e.name,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.bodySmall,
                        )
                        if (!e.isDir) {
                            Text(
                                SftpFormat.humanSize(e.size),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
    }
}
