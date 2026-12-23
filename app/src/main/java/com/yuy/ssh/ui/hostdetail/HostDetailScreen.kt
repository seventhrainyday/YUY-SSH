package com.yuy.ssh.ui.hostdetail

import androidx.compose.foundation.background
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.DeviceHub
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.yuy.ssh.data.entity.AuthType
import com.yuy.ssh.data.model.ConnectionWithTags
import com.yuy.ssh.data.repo.ConnectionRepository
import com.yuy.ssh.ssh.ConnectionConfigFactory
import com.yuy.ssh.ssh.HostKeyVerifier
import com.yuy.ssh.ssh.HostProbe
import com.yuy.ssh.ssh.HostStats
import com.yuy.ssh.ssh.JschEngine
import com.yuy.ssh.ui.connections.HostStatus
import com.yuy.ssh.ui.connections.ProbeKind
import com.yuy.ssh.ui.connections.probeKindLabel
import com.yuy.ssh.ui.connections.HostStyle
import com.yuy.ssh.ui.theme.StatusErr
import com.yuy.ssh.ui.theme.StatusOk
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

data class HostDetailUi(val cw: ConnectionWithTags, val groupName: String?)

@HiltViewModel
class HostDetailViewModel @Inject constructor(
    private val repo: ConnectionRepository,
    private val configFactory: ConnectionConfigFactory,
    savedStateHandle: SavedStateHandle,
) : ViewModel() {
    private val id: Long = savedStateHandle.get<Long>("id") ?: 0L

    val host: StateFlow<HostDetailUi?> = combine(
        repo.observeConnections(),
        repo.observeGroups(),
    ) { conns, groups ->
        val cw = conns.firstOrNull { it.connection.id == id } ?: return@combine null
        HostDetailUi(cw, groups.firstOrNull { it.id == cw.connection.groupId }?.name)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val _status = MutableStateFlow<HostStatus?>(null)
    val status: StateFlow<HostStatus?> = _status.asStateFlow()

    fun probe() {
        val c = host.value?.cw?.connection ?: return
        viewModelScope.launch {
            val config = runCatching { configFactory.build(c) }.getOrNull()
            val kind = when {
                config == null -> ProbeKind.DIRECT
                config.jumpChain.isNotEmpty() -> ProbeKind.JUMP
                config.proxy != null -> ProbeKind.PROXY
                else -> ProbeKind.DIRECT
            }
            val ms = withContext(Dispatchers.IO) {
                if (kind == ProbeKind.DIRECT) HostProbe.probe(c.host, c.port, 2_500)
                else runCatching { JschEngine().probeHandshake(config!!, HostKeyVerifier { true }, 6_000) }.getOrNull()
            }
            _status.value = HostStatus(
                online = ms != null, latencyMs = ms,
                checkedAt = System.currentTimeMillis(), kind = kind,
            )
        }
    }

    fun toggleFavorite() {
        val cw = host.value?.cw ?: return
        viewModelScope.launch { repo.setFavorite(cw.connection.id, !cw.connection.isFavorite) }
    }

    // ---- host status collection via a dedicated exec channel (does not touch terminals) ----
    private val _stats = MutableStateFlow<HostStats?>(null)
    val stats: StateFlow<HostStats?> = _stats.asStateFlow()
    private val _statsLoading = MutableStateFlow(false)
    val statsLoading: StateFlow<Boolean> = _statsLoading.asStateFlow()
    private val _statsError = MutableStateFlow<String?>(null)
    val statsError: StateFlow<String?> = _statsError.asStateFlow()

    fun collectStats() {
        val c = host.value?.cw?.connection ?: return
        if (_statsLoading.value) return
        _statsLoading.value = true
        _statsError.value = null
        viewModelScope.launch {
            try {
                val config = configFactory.build(c)
                val out = withContext(Dispatchers.IO) {
                    JschEngine().exec(config, HostKeyVerifier { true }, HostStats.COMMAND, timeoutMs = 8_000)
                }
                if (out.isBlank()) {
                    _statsError.value = "未采集到数据"
                } else {
                    _stats.value = HostStats.parse(out)
                }
            } catch (e: Throwable) {
                _statsError.value = e.message ?: e.javaClass.simpleName
            } finally {
                _statsLoading.value = false
            }
        }
    }
}

@Composable
fun HostDetailScreen(
    onBack: () -> Unit,
    onOpenTerminal: (Long) -> Unit,
    onOpenSftp: (Long) -> Unit,
    onOpenForwards: (Long) -> Unit,
    onEdit: (Long) -> Unit,
    viewModel: HostDetailViewModel = hiltViewModel(),
) {
    val host by viewModel.host.collectAsStateWithLifecycle()
    val status by viewModel.status.collectAsStateWithLifecycle()
    val stats by viewModel.stats.collectAsStateWithLifecycle()
    val statsLoading by viewModel.statsLoading.collectAsStateWithLifecycle()
    val statsError by viewModel.statsError.collectAsStateWithLifecycle()
    HostDetailContent(
        host = host,
        status = status,
        onBack = onBack,
        onOpenTerminal = onOpenTerminal,
        onOpenSftp = onOpenSftp,
        onOpenForwards = onOpenForwards,
        onEdit = onEdit,
        onProbe = viewModel::probe,
        onToggleFavorite = viewModel::toggleFavorite,
        stats = stats,
        statsLoading = statsLoading,
        statsError = statsError,
        onCollectStats = viewModel::collectStats,
    )
}

@Composable
fun HostDetailContent(
    host: HostDetailUi?,
    status: HostStatus?,
    onBack: (() -> Unit)?,
    onOpenTerminal: (Long) -> Unit,
    onOpenSftp: (Long) -> Unit,
    onOpenForwards: (Long) -> Unit,
    onEdit: (Long) -> Unit,
    onProbe: () -> Unit,
    onToggleFavorite: () -> Unit,
    stats: HostStats? = null,
    statsLoading: Boolean = false,
    statsError: String? = null,
    onCollectStats: () -> Unit = {},
    statsEnabled: Boolean = true,
) {
    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 4.dp, end = 4.dp, top = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (onBack != null) {
                IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回") }
            }
            Text("主机详情", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            host?.let { h ->
                IconButton(onClick = onToggleFavorite) {
                    Icon(
                        imageVector = if (h.cw.connection.isFavorite) Icons.Filled.Star else Icons.Outlined.StarBorder,
                        contentDescription = "收藏",
                        tint = if (h.cw.connection.isFavorite) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(onClick = { onEdit(h.cw.connection.id) }) {
                    Icon(Icons.Filled.Edit, contentDescription = "编辑")
                }
            }
        }

        if (host == null) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("主机不存在或已删除", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            return@Column
        }

        val h = host!!
        val c = h.cw.connection

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // ---- overview header ----
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier.size(64.dp).clip(CircleShape)
                        .background(HostStyle.avatarColor(HostStyle.avatarKey(h.groupName, h.cw.connection.host, h.cw.connection.id))),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        HostStyle.initialOf(c.name.ifBlank { c.host }),
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 28.sp,
                    )
                }
                Spacer(Modifier.width(16.dp))
                Column {
                    Text(c.name.ifBlank { "(未命名)" }, style = MaterialTheme.typography.headlineSmall)
                    Text(
                        "${c.username}@${c.host}:${c.port}",
                        style = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            val meta = buildList {
                h.groupName?.let { add(it) }
                h.cw.tags.forEach { add("#${it.name}") }
                if (c.vendor.isNotBlank()) add(c.vendor)
                if (c.region.isNotBlank()) add(c.region)
            }
            if (meta.isNotEmpty()) {
                Text(meta.joinToString(" · "), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
            }

            val now = System.currentTimeMillis()
            HostStyle.expiryLabel(c.expireAt, now)?.let { label ->
                val urgent = HostStyle.isExpired(c.expireAt, now) || HostStyle.isExpiringSoon(c.expireAt, now)
                Text(
                    "到期：$label" + (c.expireAt?.let { "（${HostStyle.dayString(it)}）" } ?: ""),
                    style = MaterialTheme.typography.bodySmall,
                    color = if (urgent) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            HostStyle.lastUsedLabel(c.lastUsedAt, now)?.let {
                Text("最近使用：$it", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }

            // ---- status ----
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        Modifier.size(10.dp).clip(CircleShape).background(
                            when (status?.online) {
                                true -> StatusOk
                                false -> StatusErr
                                null -> MaterialTheme.colorScheme.outline
                            }
                        )
                    )
                    Spacer(Modifier.width(10.dp))
                    val kindLabel = probeKindLabel(status?.kind ?: ProbeKind.DIRECT)
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            when (status?.online) {
                                true -> "在线 · $kindLabel" + (status?.latencyMs?.let { " · ${it}ms" } ?: "")
                                false -> "不可达（$kindLabel）"
                                null -> "状态未知"
                            },
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        if (status?.checkedAt != null && status.checkedAt > 0) {
                            Text(
                                "检测于 " + java.time.Instant.ofEpochMilli(status.checkedAt)
                                    .atZone(java.time.ZoneId.systemDefault())
                                    .toLocalTime().toString().take(5),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    FilledTonalButton(onClick = onProbe) { Text("检测在线") }
                }
            }

            // ---- quick actions ----
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                QuickAction(Icons.Filled.Terminal, "终端", Modifier.weight(1f)) { onOpenTerminal(c.id) }
                QuickAction(Icons.Filled.Folder, "文件", Modifier.weight(1f)) { onOpenSftp(c.id) }
                QuickAction(Icons.Filled.DeviceHub, "转发", Modifier.weight(1f)) { onOpenForwards(c.id) }
                QuickAction(Icons.Filled.Edit, "编辑", Modifier.weight(1f)) { onEdit(c.id) }
            }

            // ---- host status (exec) ----
            if (statsEnabled) {
                StatsCard(
                    name = c.name.ifBlank { c.host },
                    user = c.username,
                    host = c.host,
                    port = c.port,
                    stats = stats,
                    loading = statsLoading,
                    error = statsError,
                    onCollect = onCollectStats,
                )
            }

            // ---- connection params ----
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                Column(modifier = Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("连接参数", style = MaterialTheme.typography.titleSmall)
                    ParamRow("主机", c.host)
                    ParamRow("端口", c.port.toString())
                    ParamRow("用户名", c.username.ifBlank { "—" })
                    ParamRow("认证方式", authLabel(c.authType))
                    if (c.proxyId != null) ParamRow("代理", "已配置代理 #${c.proxyId}")
                    if (c.postLoginCommand.isNotBlank()) ParamRow("登录后命令", c.postLoginCommand)
                }
            }

            // ---- notes ----
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                Column(modifier = Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("备注", style = MaterialTheme.typography.titleSmall)
                    Text(c.notes.ifBlank { "无" }, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }

            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun QuickAction(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    FilledTonalButton(onClick = onClick, modifier = modifier, contentPadding = androidx.compose.foundation.layout.PaddingValues(vertical = 8.dp)) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(20.dp))
            Text(label, style = MaterialTheme.typography.labelSmall)
        }
    }
}

@Composable
private fun ParamRow(label: String, value: String) {
    Row(modifier = Modifier.fillMaxWidth()) {
        Text(label, modifier = Modifier.width(88.dp), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
    }
}

private fun authLabel(a: AuthType): String = when (a) {
    AuthType.PASSWORD -> "密码"
    AuthType.PRIVATE_KEY -> "私钥"
    AuthType.KEYBOARD_INTERACTIVE -> "键盘交互"
    AuthType.NONE -> "无"
}

@Composable
private fun StatsCard(
    name: String,
    user: String,
    host: String,
    port: Int,
    stats: HostStats?,
    loading: Boolean,
    error: String?,
    onCollect: () -> Unit,
) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
        Column(modifier = Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("主机状态", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                if (stats != null) {
                    TextButton(onClick = {
                        val md = HostStats.toMarkdown(name, user, host, port, stats)
                        val cm = ctx.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                        cm.setPrimaryClip(android.content.ClipData.newPlainText("host-report", md))
                    }) { Text("复制报告") }
                }
                TextButton(onClick = onCollect, enabled = !loading) { Text(if (loading) "采集中…" else "采集状态") }
            }
            if (error != null) {
                Text("采集失败：$error", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
            }
            val s = stats
            if (s != null) {
                StatRow("操作系统", s.os.ifBlank { "—" })
                StatRow("CPU", s.cpuModel.ifBlank { "—" } + (s.cpuCores?.let { "（$it 核）" } ?: ""))
                StatRow("负载", s.loadAvg.ifBlank { "—" })
                StatRow("内存", HostStats.humanKb(s.memUsedKb) + " / " + HostStats.humanKb(s.memTotalKb))
                StatRow("磁盘 /", HostStats.humanKb(s.diskUsedKb) + " / " + HostStats.humanKb(s.diskTotalKb))
                StatRow("运行时长", s.uptimeSeconds?.let { HostStats.formatUptime(it) } ?: "—")
            } else if (!loading && error == null) {
                Text("点「采集状态」通过独立 exec 通道读取 OS/CPU/内存/磁盘/负载", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun StatRow(label: String, value: String) {
    Row(modifier = Modifier.fillMaxWidth()) {
        Text(label, modifier = Modifier.width(88.dp), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
    }
}
