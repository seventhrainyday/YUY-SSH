package com.yuy.ssh.ui.sessions

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.yuy.ssh.session.SessionManager
import com.yuy.ssh.ui.terminal.ConnStatus
import com.yuy.ssh.ui.terminal.TerminalViewModel
import com.yuy.ssh.ui.theme.Spacing

@Composable
fun SessionsScreen(
    onOpen: (Long) -> Unit,
    viewModel: TerminalViewModel = hiltViewModel(),
) {
    val sessions by viewModel.sessionList.collectAsStateWithLifecycle()
    Column(modifier = Modifier.fillMaxSize()) {
        Text(
            "会话",
            style = MaterialTheme.typography.headlineMedium,
            modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 8.dp),
        )
        if (sessions.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("没有活动会话", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(Spacing.sm),
            ) {
                items(sessions, key = { it.id }) { s ->
                    Card(
                        onClick = { onOpen(s.connectionId) },
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(start = 16.dp, top = 12.dp, bottom = 12.dp, end = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(s.title.ifBlank { "会话" }, style = MaterialTheme.typography.titleMedium, maxLines = 1)
                                Text(
                                    text = statusLabel(s.status),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (s.status == ConnStatus.Connected) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            IconButton(onClick = { viewModel.closeSession(s.id) }) {
                                Icon(Icons.Filled.Close, contentDescription = "关闭会话")
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun statusLabel(status: ConnStatus): String = when (status) {
    ConnStatus.Idle -> "待连接"
    ConnStatus.Connecting -> "连接中…"
    ConnStatus.Connected -> "已连接"
    ConnStatus.Reconnecting -> "重新连接中…"
    ConnStatus.Disconnected -> "已断开"
}
