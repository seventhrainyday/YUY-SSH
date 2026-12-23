package com.yuy.ssh.ui.terminal

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.yuy.ssh.ui.theme.TerminalThemes

/**
 * 5C: terminal theme picker with preview cards (sample terminal content rendered in the
 * theme's real colours). Used by both the terminal menu (with live preview) and Settings.
 */
@Composable
fun TerminalThemePickerDialog(
    currentId: String,
    previewId: String = currentId,
    onPreview: (String) -> Unit = {},
    onConfirm: (String) -> Unit,
    onCancel: () -> Unit,
) {
    val ordered = TerminalThemes.all
    Dialog(onDismissRequest = onCancel) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(Modifier.padding(16.dp)) {
                Text("终端配色", style = MaterialTheme.typography.titleLarge)
                Text(
                    "点选实时预览到当前终端，确认后保存；取消还原。",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(10.dp))
                Column(
                    modifier = Modifier.heightIn(max = 400.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    ordered.chunked(2).forEach { row ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            row.forEach { theme ->
                                TerminalThemePreviewCard(
                                    themeId = theme.id,
                                    selected = theme.id == previewId,
                                    isCurrent = theme.id == currentId,
                                    modifier = Modifier.weight(1f),
                                    onClick = { onPreview(theme.id) },
                                )
                            }
                            if (row.size == 1) Spacer(Modifier.weight(1f))
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = onCancel) { Text("取消") }
                    TextButton(onClick = { onConfirm(previewId) }) { Text("确认保存") }
                }
            }
        }
    }
}

@Composable
fun TerminalThemePreviewCard(
    themeId: String,
    selected: Boolean,
    isCurrent: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val theme = TerminalThemes.byId(themeId)
    val ansi = theme.ansi
    val shape = RoundedCornerShape(16.dp)
    val low = themeId in TerminalThemes.lowContrastIds
    Column(
        modifier = modifier
            .clip(shape)
            .border(
                width = if (selected) 2.dp else 1.dp,
                color = if (selected) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.outlineVariant,
                shape = shape,
            )
            .clickable(onClick = onClick)
            .padding(6.dp),
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(112.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(theme.background)
                .padding(8.dp),
        ) {
            Column {
                SampleLine {
                    withStyle(SpanStyle(color = ansi[2], fontWeight = FontWeight.Bold)) { append("user@host") }
                    withStyle(SpanStyle(color = ansi[7])) { append(":") }
                    withStyle(SpanStyle(color = ansi[4], fontWeight = FontWeight.Bold)) { append("~") }
                    withStyle(SpanStyle(color = theme.foreground)) { append("$ ls --color") }
                }
                SampleLine {
                    withStyle(SpanStyle(color = ansi[4])) { append("drwxr-xr-x ") }
                    withStyle(SpanStyle(color = ansi[2])) { append("docs") }
                    withStyle(SpanStyle(color = theme.foreground)) { append("  ") }
                    withStyle(SpanStyle(color = ansi[3])) { append("main.kt") }
                }
                SampleLine {
                    withStyle(SpanStyle(color = ansi[5])) { append("fun ") }
                    withStyle(SpanStyle(color = ansi[6])) { append("main") }
                    withStyle(SpanStyle(color = theme.foreground)) { append("() { ") }
                    withStyle(SpanStyle(color = ansi[4])) { append("println") }
                    withStyle(SpanStyle(color = ansi[2])) { append("\"hi\"") }
                    withStyle(SpanStyle(color = theme.foreground)) { append(" }") }
                }
                SampleLine {
                    withStyle(SpanStyle(color = ansi[1])) { append("error: command not found") }
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                theme.label,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                modifier = Modifier.weight(1f),
            )
            if (isCurrent) Text("当前", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
            else if (low) Text("低对比", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error)
        }
        Text(
            theme.source,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
        )
    }
}

@Composable
private fun SampleLine(content: androidx.compose.ui.text.AnnotatedString.Builder.() -> Unit) {
    Text(
        text = buildAnnotatedString { content() },
        fontFamily = FontFamily.Monospace,
        fontSize = 9.sp,
        lineHeight = 12.sp,
        maxLines = 1,
        modifier = Modifier.padding(bottom = 2.dp),
    )
}
