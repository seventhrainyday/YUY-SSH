package com.yuy.ssh.ui.tools

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.VpnKey
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.DeviceHub
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.yuy.ssh.ui.theme.Spacing

@Composable
fun ToolsScreen(
    onOpenSnippets: () -> Unit,
    onOpenForwards: () -> Unit,
    onOpenKnownHosts: () -> Unit = {},
    onOpenProxies: () -> Unit = {},
    onOpenIdentities: () -> Unit = {},
    onOpenQrImport: () -> Unit = {},
) {
    var soon by remember { mutableStateOf<String?>(null) }

    Column(modifier = Modifier.fillMaxSize()) {
        Text(
            "工具",
            style = MaterialTheme.typography.headlineMedium,
            modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 8.dp),
        )
        ToolRow(Icons.Filled.Code, "命令片段", "分类保存、一键发送", onClick = onOpenSnippets)
        ToolRow(Icons.Filled.DeviceHub, "端口转发", "本地 / 远程 / 动态 SOCKS5", onClick = onOpenForwards)
        ToolRow(Icons.Filled.VpnKey, "密钥库", "生成 / 导入私钥，绑定多台主机", onClick = onOpenIdentities)
        ToolRow(Icons.Filled.VerifiedUser, "已知主机", "查看 / 删除已信任主机指纹", onClick = onOpenKnownHosts)
        ToolRow(Icons.Filled.Wifi, "代理", "SOCKS5 / HTTP，连通性测试", onClick = onOpenProxies)
        ToolRow(Icons.Filled.QrCode2, "二维码导入连接", "粘贴导出文本（不含密码）", onClick = onOpenQrImport)
    }

    soon?.let { name ->
        AlertDialog(
            onDismissRequest = { soon = null },
            title = { Text(name) },
            text = { Text("该功能将在阶段三提供。") },
            confirmButton = { TextButton(onClick = { soon = null }) { Text("好") } },
        )
    }
}

@Composable
private fun ToolRow(icon: ImageVector, title: String, subtitle: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.width(Spacing.lg))
        Column {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(subtitle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
