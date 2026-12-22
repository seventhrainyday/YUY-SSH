package com.yuy.ssh.ui.connections

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.yuy.ssh.data.model.ConnectionWithTags
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context

/** Shows a QR code (and copyable text) for a single connection. No secrets are included. */
@Composable
fun QrExportDialog(
    cw: ConnectionWithTags,
    groupName: String?,
    onDismiss: () -> Unit,
) {
    val ctx = LocalContext.current
    val c = cw.connection
    val text = remember(c.id) {
        ConnectionQr.encode(
            QrConnection(
                name = c.name,
                host = c.host,
                port = c.port,
                username = c.username,
                authType = c.authType,
                vendor = c.vendor,
                region = c.region,
                groupName = groupName.orEmpty(),
                tagNames = cw.tags.map { it.name },
                expireAt = c.expireAt,
                notes = c.notes,
            )
        )
    }
    val bitmap = remember(text) { QrCode.bitmap(text) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("导出二维码 · ${c.name.ifBlank { c.host }}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                if (bitmap != null) {
                    Image(
                        bitmap = bitmap.asImageBitmap(),
                        contentDescription = "连接二维码",
                        modifier = Modifier.size(220.dp),
                    )
                } else {
                    Text("二维码生成失败，可使用下方文本。", style = MaterialTheme.typography.bodySmall)
                }
                Text("二维码不含密码/私钥；导入后请补填凭据。", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(
                    text = text,
                    fontFamily = FontFamily.Monospace,
                    style = MaterialTheme.typography.labelSmall,
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                cm.setPrimaryClip(ClipData.newPlainText("connection-qr", text))
                onDismiss()
            }) { Text("复制文本") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("关闭") } },
    )
}
