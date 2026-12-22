package com.pocketssh.ui.terminal

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.connectbot.terminal.Terminal

@Composable
fun TerminalScreen(
    onBack: () -> Unit,
    viewModel: TerminalViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val prompt by viewModel.hostKeyPrompt.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) { viewModel.start() }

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
                    text = state.title.ifBlank { "终端" },
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = when (state.status) {
                        ConnStatus.Idle -> "待连接"
                        ConnStatus.Connecting -> "连接中…"
                        ConnStatus.Connected -> "已连接"
                        ConnStatus.Disconnected -> "已断开"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = when (state.status) {
                        ConnStatus.Connected -> MaterialTheme.colorScheme.primary
                        ConnStatus.Disconnected -> MaterialTheme.colorScheme.error
                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
            }
        }

        state.error?.let {
            Text(
                text = it,
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp),
            )
        }

        Terminal(
            terminalEmulator = viewModel.emulator,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            backgroundColor = Color(0xFF0B0F14),
            foregroundColor = Color(0xFFE6EDF3),
            keyboardEnabled = true,
        )

        KeyboardBar(
            ctrlArmed = state.ctrlArmed,
            altArmed = state.altArmed,
            onToggleCtrl = viewModel::toggleCtrl,
            onToggleAlt = viewModel::toggleAlt,
            onSpecial = viewModel::sendSpecial,
        )
    }

    prompt?.let { p ->
        HostKeyDialog(
            prompt = p,
            onAccept = { viewModel.answerHostKey(true) },
            onReject = { viewModel.answerHostKey(false) },
        )
    }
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
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 8.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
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
                        text = prompt.existing!!.sha256Fingerprint,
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
