package com.yuy.ssh.ui.terminal

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.AlertDialog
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.connectbot.terminal.TerminalSearchBridge

/**
 * In-terminal search using the fork's public [TerminalSearchBridge] (line text +
 * scroll-to-line). Tapping a match scrolls the viewport to that line and closes
 * the dialog. (Fork diff: TerminalScreenState is internal; Terminal() now exposes
 * onSearchBridgeAvailable.)
 */
@Composable
fun TerminalSearchDialog(
    bridge: TerminalSearchBridge?,
    onDismiss: () -> Unit,
    initialQuery: String = "",
) {
    var query by remember { mutableStateOf(initialQuery) }
    var ignoreCase by remember { mutableStateOf(true) }
    var matches by remember { mutableStateOf<List<TerminalMatch>>(emptyList()) }
    var searched by remember { mutableStateOf(false) }
    var note by remember { mutableStateOf<String?>(null) }

    fun doSearch() {
        val b = bridge
        if (b == null) {
            note = "终端尚未就绪"
            return
        }
        val text = b.lineTexts().joinToString("\n")
        matches = TerminalSearch.findMatches(text, query, ignoreCase)
        searched = true
        note = if (matches.isEmpty()) "没有匹配" else null
    }

    // 1.7.3: "搜索选中文本" opens the dialog with a prefilled query — run the search once.
    LaunchedEffect(initialQuery) {
        if (initialQuery.isNotBlank()) doSearch()
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("终端内搜索") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    label = { Text("查找文本") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("忽略大小写", modifier = Modifier.weight(1f))
                    Switch(checked = ignoreCase, onCheckedChange = { ignoreCase = it })
                }
                TextButton(onClick = { doSearch() }) { Text("搜索") }

                note?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (searched && matches.isNotEmpty()) {
                    Text(
                        "${matches.size} 处匹配（${TerminalSearch.countLinesWithMatches(matches)} 行）· 点按跳到该行",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    LazyColumn(modifier = Modifier.fillMaxWidth().heightIn(max = 220.dp)) {
                        itemsIndexed(matches) { _, m ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        bridge?.let { b ->
                                            val d = TerminalSearch.scrollDeltaFor(
                                                b.scrollbackSize, b.rows, b.scrollbackPosition, m.lineNumber - 1,
                                            )
                                            if (d != 0) b.scrollBy(d)
                                        }
                                        onDismiss()
                                    }
                                    .padding(vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    "${m.lineNumber}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(end = 8.dp),
                                )
                                Text(
                                    m.lineText.trim(),
                                    style = MaterialTheme.typography.bodySmall,
                                    fontFamily = FontFamily.Monospace,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("关闭") } },
    )
}
