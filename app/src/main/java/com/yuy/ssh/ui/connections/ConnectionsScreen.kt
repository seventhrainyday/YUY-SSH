package com.yuy.ssh.ui.connections

import androidx.compose.runtime.LaunchedEffect
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.input.pointer.pointerInput
import com.yuy.ssh.data.model.ConnectionWithTags
import com.yuy.ssh.ui.hostdetail.HostDetailContent
import com.yuy.ssh.ui.hostdetail.HostDetailUi
import com.yuy.ssh.ui.theme.StatusErr
import com.yuy.ssh.ui.theme.StatusOk

/** Stateless callbacks for the host list (keeps HostsContent screenshot-testable). */
data class HostsActions(
    val onAdd: () -> Unit = {},
    val onQuery: (String) -> Unit = {},
    val onGroupFilter: (Long?) -> Unit = {},
    val onToggleFavorites: () -> Unit = {},
    val onSort: (HostSort) -> Unit = {},
    val onToggleCollapse: (Long) -> Unit = {},
    val onToggleFavorite: (ConnectionWithTags) -> Unit = {},
    val onOpen: (Long) -> Unit = {},
    val onOpenSftp: (Long) -> Unit = {},
    val onOpenForwards: (Long) -> Unit = {},
    val onOpenDetail: (Long) -> Unit = {},
    val onEdit: (Long) -> Unit = {},
    val onDelete: (Long) -> Unit = {},
    val onClone: (Long) -> Unit = {},
    val onQr: (Long) -> Unit = {},
    val onEnterSelection: (Long) -> Unit = {},
    val onToggleSelection: (Long) -> Unit = {},
    val onClearSelection: () -> Unit = {},
    val onSelectAll: () -> Unit = {},
    val onProbe: (Long) -> Unit = {},
    val onProbeSelected: () -> Unit = {},
    val onCancelProbe: () -> Unit = {},
    val onDeleteSelected: () -> Unit = {},
    val onCopy: (String) -> Unit = {},
    val onClearMessage: () -> Unit = {},
    // 1.13 拖拽排序
    val onDragStart: () -> Unit = {},
    val onDragHost: (Long, Int) -> Unit = { _, _ -> },
    val onDragGroup: (Long, Int) -> Unit = { _, _ -> },
    val onDragEnd: () -> Unit = {},
)

@Composable
fun ConnectionsScreen(
    onAdd: () -> Unit,
    onEdit: (Long) -> Unit,
    onOpen: (Long) -> Unit,
    onOpenSftp: (Long) -> Unit = {},
    onOpenForwards: (Long) -> Unit = {},
    onOpenDetail: (Long) -> Unit = {},
    onPaletteAction: (String) -> Unit = {},
    onOpenSync: () -> Unit = {},
    viewModel: ConnectionsViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val message by viewModel.message.collectAsStateWithLifecycle()
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val snippets by viewModel.snippets.collectAsStateWithLifecycle()
    val syncStatus by viewModel.syncStatus.collectAsStateWithLifecycle()
    LaunchedEffect(state.connections) {
        val top = state.connections
            .sortedByDescending { it.connection.lastUsedAt ?: 0L }
            .take(4)
            .map { it.connection.id to it.connection.name.ifBlank { it.connection.host } }
        com.yuy.ssh.shortcut.AppShortcuts.sync(ctx, top)
    }
    val wide = LocalConfiguration.current.screenWidthDp >= 840
    var detailId by remember { mutableStateOf<Long?>(null) }
    var qrFor by remember { mutableStateOf<ConnectionWithTags?>(null) }

    var pendingDelete by remember { mutableStateOf<ConnectionWithTags?>(null) }
    var confirmDeleteSelected by remember { mutableStateOf(false) }

    val actions = HostsActions(
        onAdd = onAdd,
        onQuery = viewModel::onQueryChange,
        onGroupFilter = viewModel::onGroupFilter,
        onToggleFavorites = viewModel::onToggleFavoritesOnly,
        onSort = viewModel::setSort,
        onToggleCollapse = viewModel::toggleGroupCollapsed,
        onToggleFavorite = viewModel::toggleFavorite,
        onOpen = { id -> viewModel.onConnectionOpened(id); onOpen(id) },
        onOpenSftp = onOpenSftp,
        onOpenForwards = onOpenForwards,
        onOpenDetail = { id -> if (wide) detailId = id else onOpenDetail(id) },
        onEdit = onEdit,
        onDelete = { id -> pendingDelete = state.connections.firstOrNull { it.connection.id == id } },
        onClone = viewModel::clone,
        onQr = { id -> qrFor = state.connections.firstOrNull { it.connection.id == id } },
        onEnterSelection = viewModel::enterSelection,
        onToggleSelection = viewModel::toggleSelection,
        onClearSelection = viewModel::clearSelection,
        onSelectAll = viewModel::selectAllVisible,
        onProbe = viewModel::probe,
        onProbeSelected = viewModel::probeSelected,
        onCancelProbe = viewModel::cancelProbe,
        onDeleteSelected = { confirmDeleteSelected = true },
        onCopy = { text -> copyText(ctx, text) },
        onClearMessage = viewModel::clearMessage,
        onDragStart = viewModel::beginDrag,
        onDragHost = viewModel::dragHost,
        onDragGroup = viewModel::dragGroup,
        onDragEnd = viewModel::endDrag,
    )

    if (wide) {
        Row(modifier = Modifier.fillMaxSize()) {
            Box(modifier = Modifier.weight(1f)) {
                HostsContent(state = state, message = message, actions = actions, onPaletteAction = onPaletteAction, snippets = snippets, syncStatus = syncStatus, onSyncClick = onOpenSync)
            }
            Box(modifier = Modifier.weight(1f)) {
                val cw = state.connections.firstOrNull { it.connection.id == detailId }
                if (cw == null) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text("选择一台主机查看详情", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                } else {
                    HostDetailContent(
                        host = HostDetailUi(cw, state.groups.firstOrNull { it.id == cw.connection.groupId }?.name),
                        status = state.statuses[cw.connection.id],
                        onBack = { detailId = null },
                        onOpenTerminal = actions.onOpen,
                        onOpenSftp = actions.onOpenSftp,
                        onOpenForwards = actions.onOpenForwards,
                        onEdit = actions.onEdit,
                        onProbe = { actions.onProbe(cw.connection.id) },
                        onToggleFavorite = { actions.onToggleFavorite(cw) },
                        statsEnabled = false,
                    )
                }
            }
        }
    } else {
        HostsContent(state = state, message = message, actions = actions, onPaletteAction = onPaletteAction, snippets = snippets, syncStatus = syncStatus, onSyncClick = onOpenSync)
    }

    pendingDelete?.let { cw ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("删除主机") },
            text = { Text("确定删除「${cw.connection.name.ifBlank { cw.connection.host }}」？其凭据也会删除。") },
            confirmButton = {
                TextButton(onClick = { viewModel.delete(cw.connection.id); pendingDelete = null }) {
                    Text("删除", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = { pendingDelete = null }) { Text("取消") } },
        )
    }
    if (confirmDeleteSelected) {
        AlertDialog(
            onDismissRequest = { confirmDeleteSelected = false },
            title = { Text("批量删除") },
            text = { Text("确定删除选中的 ${state.selection.size} 台主机？") },
            confirmButton = {
                TextButton(onClick = { viewModel.deleteSelected(); confirmDeleteSelected = false }) {
                    Text("删除", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = { confirmDeleteSelected = false }) { Text("取消") } },
        )
    }

    qrFor?.let { cw ->
        QrExportDialog(
            cw = cw,
            groupName = state.groups.firstOrNull { it.id == cw.connection.groupId }?.name,
            onDismiss = { qrFor = null },
        )
    }
}

private fun copyText(ctx: Context, text: String) {
    val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    cm.setPrimaryClip(ClipData.newPlainText("host", text))
}

private sealed interface HostRow {
    data class Header(val groupId: Long?, val name: String, val count: Int, val collapsed: Boolean) : HostRow
    data class Host(val cw: ConnectionWithTags) : HostRow
}

private fun buildRows(state: ConnectionsUiState): List<HostRow> {
    if (state.connections.isEmpty()) return emptyList()
    val byGroup = state.connections.groupBy { it.connection.groupId }
    val orderedIds = state.groups.map { it.id }.filter { byGroup.containsKey(it) } +
        if (byGroup.containsKey(null)) listOf(null) else emptyList()
    val rows = mutableListOf<HostRow>()
    for (gid in orderedIds) {
        val items = byGroup[gid] ?: continue
        val name = if (gid == null) "未分组" else state.groups.firstOrNull { it.id == gid }?.name ?: "分组"
        val collapsed = gid != null && gid in state.collapsedGroups
        rows += HostRow.Header(gid, name, items.size, collapsed)
        if (!collapsed) items.forEach { rows += HostRow.Host(it) }
    }
    return rows
}

@Composable
fun HostsContent(
    state: ConnectionsUiState,
    message: String? = null,
    actions: HostsActions = HostsActions(),
    onPaletteAction: (String) -> Unit = {},
    snippets: List<com.yuy.ssh.data.entity.SnippetEntity> = emptyList(),
    syncStatus: com.yuy.ssh.sync.SyncStatus? = null,
    onSyncClick: (() -> Unit)? = null,
) {
    val now = remember { System.currentTimeMillis() }
    val rows = remember(state.connections, state.groups, state.collapsedGroups) { buildRows(state) }
    val dragThresholdPx = with(LocalDensity.current) { 64.dp.toPx() }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "主机",
                    style = MaterialTheme.typography.headlineMedium,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = "共 ${state.totalCount} 台",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            // 6B：同步状态条（配置了同步或存在冲突/离线待补同步时显示；点一下进同步页）
            if (syncStatus != null && (syncStatus.configured || syncStatus.state == com.yuy.ssh.sync.SyncState.CONFLICT ||
                    syncStatus.state == com.yuy.ssh.sync.SyncState.OFFLINE)) {
                val stColor = when (syncStatus.state) {
                    com.yuy.ssh.sync.SyncState.CONFLICT, com.yuy.ssh.sync.SyncState.ERROR -> MaterialTheme.colorScheme.error
                    com.yuy.ssh.sync.SyncState.OFFLINE -> MaterialTheme.colorScheme.tertiary
                    com.yuy.ssh.sync.SyncState.OK -> MaterialTheme.colorScheme.primary
                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                }
                Row(
                    modifier = Modifier.fillMaxWidth()
                        .clickable(enabled = onSyncClick != null) { onSyncClick?.invoke() }
                        .padding(horizontal = 20.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "同步 · " + com.yuy.ssh.ui.sync.syncStateText(syncStatus) +
                            if (syncStatus.state == com.yuy.ssh.sync.SyncState.OK && syncStatus.lastSyncAt > 0)
                                " · " + java.text.SimpleDateFormat("HH:mm", java.util.Locale.getDefault()).format(java.util.Date(syncStatus.lastSyncAt))
                            else "",
                        style = MaterialTheme.typography.labelSmall,
                        color = stColor,
                        modifier = Modifier.weight(1f),
                    )
                    if (syncStatus.state == com.yuy.ssh.sync.SyncState.OFFLINE && syncStatus.pending) {
                        Text("下次联网自动补同步", style = MaterialTheme.typography.labelSmall, color = stColor)
                    }
                }
            }

            OutlinedTextField(
                value = state.query,
                onValueChange = actions.onQuery,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp),
                singleLine = true,
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                placeholder = { Text("搜索名称 / 主机 / 标签 / 备注") },
                shape = androidx.compose.foundation.shape.RoundedCornerShape(percent = 50),
                colors = androidx.compose.material3.OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = MaterialTheme.colorScheme.primary,
                    unfocusedBorderColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(
                        alpha = if (com.yuy.ssh.ui.glass.LocalDarkScheme.current) 0.45f else 0.65f
                    ),
                    unfocusedContainerColor = com.yuy.ssh.ui.glass.Glass.surfaceTint(
                        com.yuy.ssh.ui.glass.LocalDarkScheme.current,
                        com.yuy.ssh.ui.glass.LocalGlassDim.current,
                    ),
                    focusedContainerColor = com.yuy.ssh.ui.glass.Glass.surfaceTint(
                        com.yuy.ssh.ui.glass.LocalDarkScheme.current,
                        com.yuy.ssh.ui.glass.LocalGlassDim.current,
                    ),
                ),
            )

            // 5D command palette: tool actions matching the query (hosts already filtered below)
            if (state.query.isNotBlank()) {
                val actions = listOf(
                    "新建连接" to "add", "命令片段" to "snippets", "端口转发" to "forwards",
                    "密钥库" to "identities", "已知主机" to "known-hosts", "代理" to "proxies",
                    "二维码导入" to "qr-import", "扫码导入" to "qr-scan", "外观" to "appearance",
                )
                val q = state.query.trim()
                val matched = actions.filter { it.first.contains(q, ignoreCase = true) || it.second.contains(q, ignoreCase = true) }
                val snipMatched = snippets.filter {
                    it.title.contains(q, ignoreCase = true) || it.command.contains(q, ignoreCase = true)
                }.take(5)
                if (matched.isNotEmpty() || snipMatched.isNotEmpty()) {
                    val cctx = androidx.compose.ui.platform.LocalContext.current
                    com.yuy.ssh.ui.glass.GlassCard(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)
                    ) {
                        Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                            matched.forEach { (label, key) ->
                                Row(
                                    modifier = Modifier.fillMaxWidth().clickable { onPaletteAction(key) }
                                        .padding(horizontal = 16.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text("⚡ " + label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
                                }
                            }
                            snipMatched.forEach { sn ->
                                Row(
                                    modifier = Modifier.fillMaxWidth().clickable {
                                        copyText(cctx, sn.command)
                                        android.widget.Toast.makeText(cctx, "已复制片段命令", android.widget.Toast.LENGTH_SHORT).show()
                                    }.padding(horizontal = 16.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text("⌘ " + sn.title, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
                                }
                            }
                        }
                    }
                }
            }
            LazyRow(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                item {
                    FilterPill("全部", selected = state.groupFilterId == null && !state.favoritesOnly, onClick = { actions.onGroupFilter(null) })
                }
                item {
                    FilterPill("收藏", selected = state.favoritesOnly, onClick = actions.onToggleFavorites) {
                        Icon(Icons.Filled.Star, null, Modifier.size(14.dp))
                    }
                }
                items(state.groups, key = { it.id }) { group ->
                    FilterPill(group.name, selected = state.groupFilterId == group.id, onClick = { actions.onGroupFilter(group.id) })
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("排序", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                SortChip("最近", state.sort == HostSort.RECENT) { actions.onSort(HostSort.RECENT) }
                SortChip("名称", state.sort == HostSort.NAME) { actions.onSort(HostSort.NAME) }
                SortChip("到期", state.sort == HostSort.EXPIRY) { actions.onSort(HostSort.EXPIRY) }
                SortChip("手动", state.sort == HostSort.MANUAL) { actions.onSort(HostSort.MANUAL) }
            }

            AnimatedVisibility(visible = state.selection.isNotEmpty(), enter = fadeIn(), exit = fadeOut()) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("已选 ${state.selection.size}", modifier = Modifier.weight(1f), style = MaterialTheme.typography.labelLarge)
                    TextButton(onClick = actions.onSelectAll) { Text("全选") }
                    TextButton(onClick = { if (state.probing) actions.onCancelProbe() else actions.onProbeSelected() }) {
                        Text(if (state.probing) "取消检测" else "检测在线")
                    }
                    TextButton(onClick = actions.onDeleteSelected) { Text("删除") }
                    TextButton(onClick = actions.onClearSelection) { Text("取消") }
                }
            }

            message?.let {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary, modifier = Modifier.weight(1f))
                    TextButton(onClick = actions.onClearMessage) { Text("知道了") }
                }
            }

            when {
                state.loading -> LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) { items(6) { SkeletonCard() } }

                state.connections.isEmpty() -> Box(
                    modifier = Modifier.fillMaxSize().padding(32.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = if (state.totalCount == 0) "还没有主机。点右下角 + 新建第一台。" else "没有匹配的主机。",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                else -> LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 88.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(rows, key = { r ->
                        when (r) {
                            is HostRow.Header -> "h-${r.groupId}"
                            is HostRow.Host -> "c-${r.cw.connection.id}"
                        }
                    }) { row ->
                        // 1.13：拖拽排序时占位动画
                        Box(Modifier.animateItem()) {
                            when (row) {
                                is HostRow.Header -> GroupHeader(
                                    row = row,
                                    thresholdPx = dragThresholdPx,
                                    actions = actions,
                                    onClick = { if (row.groupId != null) actions.onToggleCollapse(row.groupId) },
                                )
                                is HostRow.Host -> HostCard(
                                    cw = row.cw,
                                    status = state.statuses[row.cw.connection.id],
                                    selecting = state.selection.isNotEmpty(),
                                    selected = row.cw.connection.id in state.selection,
                                    now = now,
                                    actions = actions,
                                    groupName = state.groups.firstOrNull { it.id == row.cw.connection.groupId }?.name,
                                    certWarnText = state.certWarn[row.cw.connection.id],
                                    dragThresholdPx = dragThresholdPx,
                                )
                            }
                        }
                    }
                }
            }
        }

        val csFab = MaterialTheme.colorScheme
        val fabShape = androidx.compose.foundation.shape.RoundedCornerShape(percent = 32)
        Box(
            modifier = Modifier.align(Alignment.BottomEnd).padding(20.dp).size(58.dp)
                .then(com.yuy.ssh.ui.glass.Glass.shadowFor(fabShape, com.yuy.ssh.ui.glass.ShadowKind.Bar))
                .clip(fabShape)
                .background(androidx.compose.ui.graphics.Brush.linearGradient(listOf(csFab.primary, csFab.tertiary)))
                .border(1.dp, androidx.compose.ui.graphics.Brush.linearGradient(listOf(Color.White.copy(alpha = 0.65f), Color.White.copy(alpha = 0.08f))), fabShape)
                .clickable(onClick = actions.onAdd),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Filled.Add, contentDescription = "新建主机", tint = csFab.onPrimary)
        }
    }
}

@Composable
private fun SortChip(label: String, selected: Boolean, onClick: () -> Unit) {
    FilterPill(label, selected, onClick)
}

/**
 * Theme-aware filter chip: selected = primaryContainer (theme primary family),
 * unselected = glass tint with a visible border in BOTH light and dark themes.
 */
@Composable
private fun FilterPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    leading: (@Composable () -> Unit)? = null,
) {
    val cs = MaterialTheme.colorScheme
    val dark = com.yuy.ssh.ui.glass.LocalDarkScheme.current
    val shape = RoundedCornerShape(percent = 50)
    val bg = if (selected) cs.primaryContainer else com.yuy.ssh.ui.glass.Glass.surfaceTint(dark, false)
    val borderColor = if (selected) cs.primary.copy(alpha = 0.65f) else Color.White.copy(alpha = if (dark) 0.34f else 0.85f)
    val fg = if (selected) cs.onPrimaryContainer else cs.onSurface
    Row(
        modifier = Modifier
            .clip(shape)
            .background(bg)
            .border(1.dp, borderColor, shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        if (leading != null) {
            androidx.compose.runtime.CompositionLocalProvider(
                androidx.compose.material3.LocalContentColor provides fg
            ) { leading() }
        }
        Text(label, color = fg, style = MaterialTheme.typography.labelMedium)
    }
}

@Composable
private fun GroupHeader(
    row: HostRow.Header,
    thresholdPx: Float = 64f,
    actions: HostsActions = HostsActions(),
    onClick: () -> Unit,
) {
    val haptic = LocalHapticFeedback.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .pointerInput(row.groupId) {
                val gid = row.groupId ?: return@pointerInput
                var acc = 0f
                detectDragGesturesAfterLongPress(
                    onDragStart = {
                        acc = 0f
                        runCatching { haptic.performHapticFeedback(HapticFeedbackType.LongPress) }
                        actions.onDragStart()
                    },
                    onDrag = { change, amount ->
                        change.consume()
                        acc += amount.y
                        if (acc > thresholdPx) {
                            acc = 0f
                            actions.onDragGroup(gid, 1)
                            runCatching { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
                        } else if (acc < -thresholdPx) {
                            acc = 0f
                            actions.onDragGroup(gid, -1)
                            runCatching { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
                        }
                    },
                    onDragEnd = { actions.onDragEnd() },
                    onDragCancel = { actions.onDragEnd() },
                )
            }
            .clickable(enabled = row.groupId != null, onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(row.name, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.width(6.dp))
        Text("${row.count}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.weight(1f))
        if (row.groupId != null) {
            Icon(
                imageVector = Icons.Filled.ExpandMore,
                contentDescription = if (row.collapsed) "展开" else "折叠",
                modifier = Modifier.size(18.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun HostCard(
    cw: ConnectionWithTags,
    groupName: String?,
    status: HostStatus?,
    selecting: Boolean,
    selected: Boolean,
    now: Long,
    actions: HostsActions,
    certWarnText: String? = null,
    dragThresholdPx: Float = 64f,
) {
    val c = cw.connection
    var menu by remember { mutableStateOf(false) }
    val haptic = LocalHapticFeedback.current
    // 1.13：长按拖拽排序（同一手势：长按后不动就松手 = 打开菜单；拖动超过阈值 = 换位并触觉反馈）
    val dragModifier = Modifier.pointerInput(c.id, selecting) {
        if (selecting) return@pointerInput
        var acc = 0f
        var moved = false
        detectDragGesturesAfterLongPress(
            onDragStart = {
                acc = 0f
                moved = false
                runCatching { haptic.performHapticFeedback(HapticFeedbackType.LongPress) }
                actions.onDragStart()
            },
            onDrag = { change, amount ->
                change.consume()
                acc += amount.y
                if (acc > dragThresholdPx) {
                    moved = true
                    acc = 0f
                    actions.onDragHost(c.id, 1)
                    runCatching { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
                } else if (acc < -dragThresholdPx) {
                    moved = true
                    acc = 0f
                    actions.onDragHost(c.id, -1)
                    runCatching { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
                }
            },
            onDragEnd = {
                actions.onDragEnd()
                if (!moved) menu = true
            },
            onDragCancel = { actions.onDragEnd() },
        )
    }

    val dismissState = rememberSwipeToDismissBoxState(
        confirmValueChange = { v ->
            if (v == SwipeToDismissBoxValue.EndToStart) actions.onOpen(c.id)
            false
        },
    )
    SwipeToDismissBox(
        state = dismissState,
        enableDismissFromStartToEnd = false,
        gesturesEnabled = !selecting,
        backgroundContent = {
            // Only draw the swipe background while actually swiping: the glass card is
            // translucent, so a permanently drawn "连接" label bleeds through it.
            if (dismissState.dismissDirection != SwipeToDismissBoxValue.Settled) {
                Box(
                    modifier = Modifier.fillMaxSize().clip(MaterialTheme.shapes.medium)
                        .background(MaterialTheme.colorScheme.primaryContainer).padding(horizontal = 20.dp),
                    contentAlignment = Alignment.CenterEnd,
                ) {
                    Text("连接", color = MaterialTheme.colorScheme.onPrimaryContainer, style = MaterialTheme.typography.labelLarge)
                }
            }
        },
    ) {
    com.yuy.ssh.ui.glass.GlassCard(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(if (selected) 22.dp else com.yuy.ssh.ui.glass.Glass.corner),
    ) {
        Box {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .combinedClickable(
                        onClick = { if (selecting) actions.onToggleSelection(c.id) else actions.onOpenDetail(c.id) },
                    )
                    .then(dragModifier)
                    .padding(start = 12.dp, top = 12.dp, bottom = 12.dp, end = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (selecting) {
                    Checkbox(checked = selected, onCheckedChange = { actions.onToggleSelection(c.id) })
                }
                HostAvatar(name = c.name.ifBlank { c.host }, key = HostStyle.avatarKey(groupName, c.host, c.id))
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = c.name.ifBlank { "(未命名)" },
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "${c.username}@${c.host}:${c.port}",
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (certWarnText != null) {
                        Text(
                            text = certWarnText,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                    val meta = buildList {
                        groupName?.let { add(it) }
                        cw.tags.forEach { add("#${it.name}") }
                        if (c.vendor.isNotBlank()) add(c.vendor)
                        if (c.region.isNotBlank()) add(c.region)
                    }.joinToString(" · ")
                    if (meta.isNotBlank()) {
                        Text(
                            text = meta,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    val expiry = HostStyle.expiryLabel(c.expireAt, now)
                    val lastUsed = HostStyle.lastUsedLabel(c.lastUsedAt, now)
                    if (expiry != null || lastUsed != null) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (expiry != null) {
                                val urgent = HostStyle.isExpired(c.expireAt, now) || HostStyle.isExpiringSoon(c.expireAt, now)
                                Text(
                                    text = expiry,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (urgent) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                if (lastUsed != null) Text(" · ", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            if (lastUsed != null) {
                                Text(lastUsed, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    StatusDot(status)
                    if (status != null && status.checkedAt > 0) {
                        val stale = ProbeDisplay.isStale(status, now)
                        val gray = stale || status.latencyMs == null
                        val lat = ProbeDisplay.latencyText(status)
                        if (lat.isNotEmpty()) {
                            Text(
                                lat,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (gray) MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Text(
                            text = if (status.online == false) "不可达" else ProbeDisplay.wayAndTime(status),
                            style = MaterialTheme.typography.labelSmall,
                            color = when {
                                status.online == false -> MaterialTheme.colorScheme.error
                                stale -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
                                else -> MaterialTheme.colorScheme.onSurfaceVariant
                            },
                        )
                    }
                }
                if (!selecting) {
                    IconButton(onClick = { actions.onToggleFavorite(cw) }) {
                        Icon(
                            imageVector = if (c.isFavorite) Icons.Filled.Star else Icons.Outlined.StarBorder,
                            contentDescription = if (c.isFavorite) "取消收藏" else "收藏",
                            tint = if (c.isFavorite) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                DropdownMenuItem(text = { Text("连接") }, onClick = { menu = false; actions.onOpen(c.id) })
                DropdownMenuItem(text = { Text("文件（SFTP）") }, onClick = { menu = false; actions.onOpenSftp(c.id) })
                DropdownMenuItem(text = { Text("端口转发") }, onClick = { menu = false; actions.onOpenForwards(c.id) })
                DropdownMenuItem(text = { Text("检测在线") }, onClick = { menu = false; actions.onProbe(c.id) })
                DropdownMenuItem(
                    text = { Text("复制地址") },
                    onClick = { menu = false; actions.onCopy("${c.username}@${c.host}:${c.port}") },
                )
                DropdownMenuItem(text = { Text("多选") }, onClick = { menu = false; actions.onEnterSelection(c.id) })
                DropdownMenuItem(text = { Text("二维码") }, onClick = { menu = false; actions.onQr(c.id) })
                DropdownMenuItem(text = { Text("克隆") }, onClick = { menu = false; actions.onClone(c.id) })
                DropdownMenuItem(text = { Text("编辑") }, onClick = { menu = false; actions.onEdit(c.id) })
                DropdownMenuItem(text = { Text("删除") }, onClick = { menu = false; actions.onDelete(c.id) })
            }
        }
    }
    }
}

@Composable
private fun HostAvatar(name: String, key: String) {
    com.yuy.ssh.ui.glass.GradientBadge(
        colors = HostStyle.avatarGradient(key),
        size = 42.dp,
    ) {
        Text(
            text = HostStyle.initialOf(name),
            color = Color.White,
            fontWeight = FontWeight.Bold,
            fontSize = 18.sp,
        )
    }
}

@Composable
private fun StatusDot(status: HostStatus?) {
    // online = saturated green disc, offline = saturated red disc,
    // unknown/undetected = hollow ring, each with a contrasting ring so it reads on glass.
    val cs = MaterialTheme.colorScheme
    val ring = cs.surface.copy(alpha = 0.95f)
    Box(modifier = Modifier.size(14.dp), contentAlignment = Alignment.Center) {
        when (status?.online) {
            true -> Box(
                Modifier.size(12.dp).clip(CircleShape).background(StatusOk)
                    .border(1.5.dp, ring, CircleShape)
            )
            false -> Box(
                Modifier.size(12.dp).clip(CircleShape).background(StatusErr)
                    .border(1.5.dp, ring, CircleShape)
            )
            null -> Box(
                Modifier.size(11.dp).clip(CircleShape)
                    .border(1.5.dp, cs.onSurfaceVariant, CircleShape)
            )
        }
    }
}

@Composable
private fun SkeletonCard() {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(40.dp).clip(CircleShape).background(MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)))
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Box(Modifier.fillMaxWidth(0.5f).height(14.dp).clip(CircleShape).background(MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)))
                Spacer(Modifier.height(8.dp))
                Box(Modifier.fillMaxWidth(0.7f).height(10.dp).clip(CircleShape).background(MaterialTheme.colorScheme.outline.copy(alpha = 0.18f)))
            }
        }
    }
}
