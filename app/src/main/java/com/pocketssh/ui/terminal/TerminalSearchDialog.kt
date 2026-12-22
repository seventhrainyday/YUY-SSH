package com.pocketssh.ui.terminal

import android.content.ClipData
import android.content.ClipboardManager
import android.os.Build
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.connectbot.terminal.SelectionController

/**
 * In-terminal search. Reads the full retained text (scrollback + screen) via the
 * public [SelectionController] (`selectAll` + `copySelection`), then lists matching
 * lines. Note: termlib does not expose a public scroll API, so we cannot jump the
 * viewport to a match — tapping a match copies that line instead.
 */
@Composable
fun TerminalSearchDialog(
    controller: SelectionController?,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val clipboard = context.getSystemService(ClipboardManager::class.java)

    var query by remember { mutableStateOf("") }
    var ignoreCase by remember { mutableStateOf(true) }
    var matches by remember { mutableStateOf<List<TerminalMatch>>(emptyList()) }
    var searched by remember { mutableStateOf(false) }
    var note by remember { mutableStateOf<String?>(null) }

    fun doSearch() {
        val c = controller
        if (c == null) {
            note = "终端尚未就绪"
            return
        }
        val text = runCatching { grabAllText(c, clipboard) }.getOrDefault("")
        matches = TerminalSearch.findMatches(text, query, ignoreCase)
        searched = true
        note = if (matches.isEmpty()) "没有匹配" else null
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
                        "${matches.size} 处匹配（${TerminalSearch.countLinesWithMatches(matches)} 行）",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                        "点按某行复制它；term 库无公开滚动接口，无法自动滚到该行。",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    LazyColumn(modifier = Modifier.fillMaxWidth().heightIn(max = 220.dp)) {
                        itemsIndexed(matches) { _, m ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        clipboard.setPrimaryClip(ClipData.newPlainText("line", m.lineText))
                                        note = "已复制第 ${m.lineNumber} 行"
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

private fun grabAllText(controller: SelectionController, clipboard: ClipboardManager): String {
    val prev = runCatching { clipboard.primaryClip }.getOrNull()
    controller.selectAll()
    val text = controller.copySelection()
    runCatching {
        if (prev != null) {
            clipboard.setPrimaryClip(prev)
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            clipboard.clearPrimaryClip()
        } else {
            clipboard.setPrimaryClip(ClipData.newPlainText("", ""))
        }
    }
    return text
}
