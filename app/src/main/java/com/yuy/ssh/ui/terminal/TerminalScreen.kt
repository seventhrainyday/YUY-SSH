package com.yuy.ssh.ui.terminal

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.yuy.ssh.data.entity.SnippetEntity
import com.yuy.ssh.session.SessionManager
import com.yuy.ssh.ui.theme.TerminalThemes
import org.connectbot.terminal.TerminalSearchBridge
import org.connectbot.terminal.Terminal
@Composable
fun TerminalScreen(
    onBack: () -> Unit,
    onOpenSftp: (Long) -> Unit = {},
    viewModel: TerminalViewModel = hiltViewModel(),
) {
    val sessions by viewModel.sessionList.collectAsStateWithLifecycle()
    val activeId by viewModel.activeId.collectAsStateWithLifecycle()
    val prompt by viewModel.hostKeyPrompt.collectAsStateWithLifecycle()
    val snippets by viewModel.snippets.collectAsStateWithLifecycle()
    val active = sessions.firstOrNull { it.id == activeId }
    var showSnippets by remember { mutableStateOf(false) }
    var showSearch by remember { mutableStateOf(false) }

    val terminalThemeId by viewModel.terminalThemeId.collectAsStateWithLifecycle()
    val terminalFontSp by viewModel.terminalFontSp.collectAsStateWithLifecycle()
    val keepScreenOn by viewModel.keepScreenOn.collectAsStateWithLifecycle()
    val termTheme = TerminalThemes.byId(terminalThemeId)

    val rootView = LocalView.current
    DisposableEffect(keepScreenOn) {
        rootView.keepScreenOn = keepScreenOn
        onDispose { rootView.keepScreenOn = false }
    }
    var searchBridge by remember { mutableStateOf<TerminalSearchBridge?>(null) }

    LaunchedEffect(sessions.isEmpty()) {
        if (sessions.isEmpty()) onBack()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 4.dp, end = 12.dp, top = 8.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = active?.title ?: "终端",
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = statusLabel(active?.status),
                    style = MaterialTheme.typography.labelSmall,
                    color = statusColor(active?.status),
                )
            }
            if (active != null) {
                TextButton(onClick = { onOpenSftp(active.connectionId) }) { Text("SFTP") }
            }
        }

        if (sessions.isNotEmpty()) {
            SessionTabs(
                sessions = sessions,
                activeId = activeId,
                onSelect = viewModel::setActive,
                onClose = viewModel::closeSession,
            )
        }

        active?.error?.let {
            Text(
                text = it,
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp),
            )
        }

        val emulator = activeId?.let { viewModel.emulatorFor(it) }
        if (emulator != null) {
            Terminal(
                terminalEmulator = emulator,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                backgroundColor = termTheme.background,
                foregroundColor = termTheme.foreground,
                initialFontSize = terminalFontSp.sp,
                minFontSize = (terminalFontSp - 4f).coerceAtLeast(6f).sp,
                maxFontSize = (terminalFontSp + 18f).sp,
                keyboardEnabled = true,
                onSearchBridgeAvailable = { searchBridge = it },
            )
            LaunchedEffect(emulator, terminalThemeId) {
                runCatching { emulator.setAnsiPalette(TerminalThemes.ansiArgb(termTheme)) }
            }

            val id = activeId
            KeyboardBar(
                ctrlArmed = active?.ctrlArmed ?: false,
                altArmed = active?.altArmed ?: false,
                onToggleCtrl = { if (id != null) viewModel.toggleCtrl(id) },
                onToggleAlt = { if (id != null) viewModel.toggleAlt(id) },
                onSpecial = { seq -> if (id != null) viewModel.sendSpecial(id, seq) },
                onOpenSnippets = { showSnippets = true },
                onOpenSearch = { showSearch = true },
            )
        } else {
            Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                Text("没有活动会话", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }

    prompt?.let { p ->
        HostKeyDialog(
            prompt = p,
            onAccept = { viewModel.answerHostKey(true) },
            onReject = { viewModel.answerHostKey(false) },
        )
    }

    if (showSnippets) {
        SnippetPickerDialog(
            snippets = snippets,
            onDismiss = { showSnippets = false },
            onPick = { command ->
                viewModel.sendSnippet(command)
                showSnippets = false
            },
        )
    }

    if (showSearch) {
        TerminalSearchDialog(
            bridge = searchBridge,
            onDismiss = { showSearch = false },
        )
    }
}

private fun statusLabel(status: ConnStatus?): String = when (status) {
    null, ConnStatus.Idle -> "待连接"
    ConnStatus.Connecting -> "连接中…"
    ConnStatus.Connected -> "已连接"
    ConnStatus.Reconnecting -> "重新连接中…"
    ConnStatus.Disconnected -> "已断开"
}

@Composable
private fun statusColor(status: ConnStatus?): Color = when (status) {
    ConnStatus.Connected -> MaterialTheme.colorScheme.primary
    ConnStatus.Disconnected -> MaterialTheme.colorScheme.error
    else -> MaterialTheme.colorScheme.onSurfaceVariant
}

@Composable
private fun SessionTabs(
    sessions: List<SessionManager.SessionUi>,
    activeId: String?,
    onSelect: (String) -> Unit,
    onClose: (String) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 8.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        sessions.forEach { s ->
            val active = s.id == activeId
            Surface(
                onClick = { onSelect(s.id) },
                shape = MaterialTheme.shapes.small,
                color = if (active) {
                    MaterialTheme.colorScheme.primaryContainer
                } else {
                    MaterialTheme.colorScheme.surfaceVariant
                },
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(start = 12.dp),
                ) {
                    Text(
                        text = s.title,
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.widthIn(max = 140.dp),
                    )
                    IconButton(
                        onClick = { onClose(s.id) },
                        modifier = Modifier.size(32.dp),
                    ) {
                        Icon(
                            Icons.Filled.Close,
                            contentDescription = "关闭会话",
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SnippetPickerDialog(
    snippets: List<SnippetEntity>,
    onDismiss: () -> Unit,
    onPick: (String) -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("命令片段") },
        text = {
            if (snippets.isEmpty()) {
                Text(
                    "还没有片段。到「设置 → 命令片段」里新建。",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    snippets.groupBy { it.category.ifBlank { "未分类" } }.forEach { (cat, list) ->
                        Text(
                            cat,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        list.forEach { s ->
                            TextButton(
                                onClick = { onPick(s.command) },
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(modifier = Modifier.fillMaxWidth()) {
                                    Text(s.title, style = MaterialTheme.typography.bodyMedium)
                                    Text(
                                        s.command,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontFamily = FontFamily.Monospace,
                                    )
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

private val SPECIAL_KEYS: List<Pair<String, String>> = listOf(
    "Esc" to "\u001b", "Tab" to "\t",
    "↑" to "\u001b[A", "↓" to "\u001b[B", "←" to "\u001b[D", "→" to "\u001b[C",
    "PgUp" to "\u001b[5~", "PgDn" to "\u001b[6~", "Home" to "\u001b[H", "End" to "\u001b[F",
    "-" to "-", "/" to "/", "|" to "|", "~" to "~", "_" to "_", ":" to ":", "*" to "*",
)

@Composable
private fun KeyboardBar(
    ctrlArmed: Boolean,
    altArmed: Boolean,
    onToggleCtrl: () -> Unit,
    onToggleAlt: () -> Unit,
    onSpecial: (String) -> Unit,
    onOpenSnippets: () -> Unit,
    onOpenSearch: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 8.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        KeyButton("片段", active = false, onClick = onOpenSnippets)
        KeyButton("搜索", active = false, onClick = onOpenSearch)
        KeyButton("Ctrl", active = ctrlArmed, onClick = onToggleCtrl)
        KeyButton("Alt", active = altArmed, onClick = onToggleAlt)
        SPECIAL_KEYS.forEach { (label, seq) ->
            KeyButton(label, active = false, onClick = { onSpecial(seq) })
        }
    }
}

@Composable
private fun KeyButton(label: String, active: Boolean, onClick: () -> Unit) {
    FilledTonalButton(
        onClick = onClick,
        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
        modifier = Modifier.height(40.dp),
        colors = if (active) {
            ButtonDefaults.filledTonalButtonColors(
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
            )
        } else {
            ButtonDefaults.filledTonalButtonColors()
        },
    ) {
        Text(label, style = MaterialTheme.typography.labelMedium)
    }
}

@Composable
private fun HostKeyDialog(
    prompt: HostKeyPrompt,
    onAccept: () -> Unit,
    onReject: () -> Unit,
) {
    val changed = prompt.existing != null
    AlertDialog(
        onDismissRequest = onReject,
        title = { Text(if (changed) "⚠ 主机指纹已变更" else "确认主机指纹") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("${prompt.info.host}:${prompt.info.port}  (${prompt.info.keyType})")
                Text(
                    text = prompt.info.sha256Fingerprint,
                    fontFamily = FontFamily.Monospace,
                    style = MaterialTheme.typography.bodySmall,
                )
                if (changed) {
                    Text(
                        "之前的指纹：",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                    Text(
                        text = prompt.existing?.sha256Fingerprint ?: "",
                        fontFamily = FontFamily.Monospace,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                    Text(
                        "指纹发生变化，可能存在中间人攻击。除非你确认服务器已重装，否则请拒绝。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                } else {
                    Text(
                        "首次连接此主机。请核对上面的指纹后再决定是否信任。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onAccept) { Text(if (changed) "仍然信任" else "信任并继续") }
        },
        dismissButton = {
            TextButton(onClick = onReject) { Text("拒绝") }
        },
    )
}
