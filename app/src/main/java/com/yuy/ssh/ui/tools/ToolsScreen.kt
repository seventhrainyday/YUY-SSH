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
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.DeviceHub
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.VpnKey
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.Card
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.layout.size
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.yuy.ssh.ui.theme.Spacing

@Composable
fun ToolsScreen(
    onOpenSnippets: () -> Unit,
    onOpenForwards: () -> Unit,
    onOpenKnownHosts: () -> Unit = {},
    onOpenProxies: () -> Unit = {},
    onOpenIdentities: () -> Unit = {},
    onOpenQrImport: () -> Unit = {},
    onOpenAuthCenter: () -> Unit = {},
    viewModel: ToolsViewModel = hiltViewModel(),
) {
    val counts by viewModel.counts.collectAsStateWithLifecycle()
    ToolsContent(
        counts = counts,
        onOpenSnippets = onOpenSnippets,
        onOpenForwards = onOpenForwards,
        onOpenKnownHosts = onOpenKnownHosts,
        onOpenProxies = onOpenProxies,
        onOpenIdentities = onOpenIdentities,
        onOpenQrImport = onOpenQrImport,
        onOpenAuthCenter = onOpenAuthCenter,
    )
}

/** Stateless content so screenshot tests can render it without Hilt. */
@Composable
fun ToolsContent(
    counts: ToolCounts = ToolCounts(),
    onOpenSnippets: () -> Unit = {},
    onOpenForwards: () -> Unit = {},
    onOpenKnownHosts: () -> Unit = {},
    onOpenProxies: () -> Unit = {},
    onOpenIdentities: () -> Unit = {},
    onOpenQrImport: () -> Unit = {},
    onOpenAuthCenter: () -> Unit = {},
) {
    Column(modifier = Modifier.fillMaxSize()) {
        Text(
            "工具",
            style = MaterialTheme.typography.headlineMedium,
            modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 8.dp),
        )
        com.yuy.ssh.ui.glass.GlassCard(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
            Column {
                ToolRow(
                    Icons.Filled.AccountCircle, "认证中心", "身份 / 密钥 / 证书 / 密码，一处管理",
                    badge = "6A", onClick = onOpenAuthCenter,
                )
                HorizontalDivider()
                ToolRow(
                    Icons.Filled.Code, "命令片段", "分类保存、一键发送",
                    badge = "${counts.snippets} 条", onClick = onOpenSnippets,
                )
                HorizontalDivider()
                ToolRow(
                    Icons.Filled.DeviceHub, "端口转发", "本地 / 远程 / 动态 SOCKS5",
                    badge = if (counts.forwardsRunning > 0) "${counts.forwards} 条 · ${counts.forwardsRunning} 运行中"
                    else "${counts.forwards} 条",
                    onClick = onOpenForwards,
                )
                HorizontalDivider()
                ToolRow(
                    Icons.Filled.VpnKey, "密钥库", "生成 / 导入私钥，绑定多台主机",
                    badge = "${counts.identities} 把", onClick = onOpenIdentities,
                )
                HorizontalDivider()
                ToolRow(
                    Icons.Filled.VerifiedUser, "已知主机", "查看 / 删除已信任主机指纹",
                    badge = "${counts.knownHosts} 条", onClick = onOpenKnownHosts,
                )
                HorizontalDivider()
                ToolRow(
                    Icons.Filled.Wifi, "代理", "SOCKS5 / HTTP，连通性测试",
                    badge = "${counts.proxies} 个", onClick = onOpenProxies,
                )
                HorizontalDivider()
                ToolRow(
                    Icons.Filled.QrCode2, "二维码导入连接", "扫码或粘贴导出文本（不含密码）",
                    badge = "", onClick = onOpenQrImport,
                )
            }
        }
    }
}

@Composable
private fun ToolRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    badge: String = "",
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        com.yuy.ssh.ui.glass.GradientBadge(
            colors = com.yuy.ssh.ui.connections.HostStyle.avatarGradient(title),
            size = 36.dp,
        ) {
            Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
        }
        Spacer(Modifier.width(Spacing.lg))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(subtitle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (badge.isNotBlank()) {
            Text(
                badge,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
