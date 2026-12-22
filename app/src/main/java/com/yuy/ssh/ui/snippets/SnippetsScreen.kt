package com.yuy.ssh.ui.snippets

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.yuy.ssh.data.entity.SnippetEntity

@Composable
fun SnippetsScreen(
    onBack: () -> Unit,
    viewModel: SnippetsViewModel = hiltViewModel(),
) {
    val snippets by viewModel.snippets.collectAsStateWithLifecycle()
    val favorites by viewModel.favorites.collectAsStateWithLifecycle()
    var query by remember { mutableStateOf("") }
    var dialogVisible by remember { mutableStateOf(false) }
    var dialogTarget by remember { mutableStateOf<SnippetEntity?>(null) }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            androidx.compose.foundation.layout.Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 4.dp, end = 12.dp, top = 8.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                }
                Text(
                    text = "命令片段",
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.padding(start = 4.dp),
                )
            }

            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                singleLine = true,
                placeholder = { Text("搜索片段（名称 / 命令 / 分类）") },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
            )

            val filtered = snippets.filter {
                query.isBlank() || it.title.contains(query, true) || it.command.contains(query, true) ||
                    it.category.contains(query, true)
            }
            if (filtered.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
                    Text(
                        "还没有片段。点右下角 + 新建（例如 df -h）。",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(
                        start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp,
                    ),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    filtered.groupBy { it.category.ifBlank { "未分类" } }.forEach { (category, list) ->
                        item(key = "hdr-$category") {
                            Text(
                                text = category,
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(top = 8.dp, bottom = 2.dp),
                            )
                        }
                        items(list.sortedByDescending { it.id in favorites }, key = { it.id }) { snippet ->
                            Card(
                                onClick = {
                                    dialogTarget = snippet
                                    dialogVisible = true
                                },
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                            ) {
                                androidx.compose.foundation.layout.Row(verticalAlignment = Alignment.CenterVertically) {
                                    Column(modifier = Modifier.weight(1f).padding(16.dp)) {
                                        Text(
                                            snippet.title + if (snippet.autoRun) "  · 登录后自动" else "",
                                            style = MaterialTheme.typography.titleMedium,
                                        )
                                        Text(
                                            text = snippet.command,
                                            style = MaterialTheme.typography.bodySmall,
                                            fontFamily = FontFamily.Monospace,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    IconButton(onClick = { viewModel.toggleFavorite(snippet.id) }) {
                                        Icon(
                                            imageVector = if (snippet.id in favorites) Icons.Filled.Star else Icons.Outlined.StarBorder,
                                            contentDescription = "收藏",
                                            tint = if (snippet.id in favorites) MaterialTheme.colorScheme.primary
                                            else MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        FloatingActionButton(
            onClick = {
                dialogTarget = null
                dialogVisible = true
            },
            modifier = Modifier.align(Alignment.BottomEnd).padding(20.dp),
        ) {
            Icon(Icons.Filled.Add, contentDescription = "新建片段")
        }
    }

    if (dialogVisible) {
        SnippetEditDialog(
            initial = dialogTarget,
            onDismiss = { dialogVisible = false },
            onSave = { snippet ->
                viewModel.save(snippet)
                dialogVisible = false
            },
            onDelete = { snippet ->
                viewModel.delete(snippet)
                dialogVisible = false
            },
        )
    }
}

@Composable
private fun SnippetEditDialog(
    initial: SnippetEntity?,
    onDismiss: () -> Unit,
    onSave: (SnippetEntity) -> Unit,
    onDelete: (SnippetEntity) -> Unit,
) {
    var category by remember { mutableStateOf(initial?.category ?: "") }
    var title by remember { mutableStateOf(initial?.title ?: "") }
    var command by remember { mutableStateOf(initial?.command ?: "") }
    var autoRun by remember { mutableStateOf(initial?.autoRun ?: false) }
    val hasPlaceholder = SnippetUtils.placeholders(command).isNotEmpty()
    val dangerous = SnippetUtils.isDangerous(command)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "新建片段" else "编辑片段") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = category, onValueChange = { category = it },
                    label = { Text("分类（可选）") }, singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = title, onValueChange = { title = it },
                    label = { Text("名称") }, singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = command, onValueChange = { command = it },
                    label = { Text("命令") }, modifier = Modifier.fillMaxWidth(),
                )
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("登录后自动执行", style = MaterialTheme.typography.bodyMedium)
                        if (hasPlaceholder || dangerous) {
                            Text(
                                if (hasPlaceholder) "含 {{变量}}，不能自动执行" else "命中危险命令规则，不能自动执行",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.error,
                            )
                        }
                    }
                    androidx.compose.material3.Switch(
                        checked = autoRun && !hasPlaceholder && !dangerous,
                        enabled = !hasPlaceholder && !dangerous,
                        onCheckedChange = { autoRun = it },
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    if (title.isNotBlank() && command.isNotBlank()) {
                        onSave(
                            SnippetEntity(
                                id = initial?.id ?: 0,
                                category = category.trim(),
                                title = title.trim(),
                                command = command.trim(),
                                autoRun = autoRun && !hasPlaceholder && !dangerous,
                            )
                        )
                    }
                },
            ) { Text("保存") }
        },
        dismissButton = {
            androidx.compose.foundation.layout.Row {
                if (initial != null) {
                    TextButton(onClick = { onDelete(initial) }) {
                        Text("删除", color = MaterialTheme.colorScheme.error)
                    }
                }
                TextButton(onClick = onDismiss) { Text("取消") }
            }
        },
    )
}
