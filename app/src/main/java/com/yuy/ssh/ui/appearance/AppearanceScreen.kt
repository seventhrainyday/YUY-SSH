package com.yuy.ssh.ui.appearance

import android.content.Intent
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.yuy.ssh.data.settings.AppSettings
import com.yuy.ssh.ui.glass.GlassChip
import com.yuy.ssh.ui.theme.AppThemes
import com.yuy.ssh.ui.theme.AppThemeSpec
import com.yuy.ssh.ui.theme.ThemeMode
import com.yuy.ssh.ui.theme.TerminalThemes
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject

@HiltViewModel
class AppearanceViewModel @Inject constructor(
    val settings: AppSettings,
) : ViewModel()

@Composable
fun AppearanceScreen(
    onBack: () -> Unit,
    viewModel: AppearanceViewModel = hiltViewModel(),
) {
    val ctx = LocalContext.current
    val s = viewModel.settings
    val themeMode by s.themeMode.collectAsStateWithLifecycle()
    val appThemeId by s.appThemeId.collectAsStateWithLifecycle()
    val dynamicColor by s.dynamicColor.collectAsStateWithLifecycle()
    val glassEnabled by s.glassEnabled.collectAsStateWithLifecycle()
    val glassDim by s.glassDim.collectAsStateWithLifecycle()
    val wallpaperUri by s.wallpaperUri.collectAsStateWithLifecycle()
    val follow by s.terminalFollowApp.collectAsStateWithLifecycle()

    val pickImage = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            runCatching {
                ctx.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            s.setWallpaperUri(uri.toString())
        }
    }

    Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 4.dp, end = 12.dp, top = 8.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回") }
            Text("外观", style = MaterialTheme.typography.titleLarge)
        }

        Section("主题模式")
        Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(
                ThemeMode.SYSTEM to "跟随系统",
                ThemeMode.LIGHT to "浅色",
                ThemeMode.DARK to "深色",
            ).forEach { (mode, label) ->
                GlassChip(selected = themeMode == mode, onClick = { s.setThemeMode(mode) }) {
                    Text(label, style = MaterialTheme.typography.labelMedium)
                }
            }
        }

        Section("配色主题（玻璃材质）")
        val rows = AppThemes.all.chunked(2)
        Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            rows.forEach { row ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    row.forEach { spec ->
                        ThemePreviewCard(
                            spec = spec,
                            selected = appThemeId == spec.id,
                            modifier = Modifier.weight(1f),
                            onClick = { s.setAppThemeId(spec.id) },
                        )
                    }
                    if (row.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }

        Section("玻璃效果")
        ToggleRow("关闭玻璃效果（纯色兜底）", !glassEnabled) { wantPlain -> s.setGlassEnabled(!wantPlain) }
        ToggleRow("降低透明度（更不透明，提升可读性）", glassDim) { s.setGlassDim(it) }
        Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = { pickImage.launch(arrayOf("image/*")) }) { Text("选择壁纸图片…") }
            if (!wallpaperUri.isNullOrBlank()) {
                TextButton(onClick = { s.setWallpaperUri(null) }) { Text("清除壁纸") }
            }
        }
        Text(
            "自定义壁纸会自动压暗（深色主题）/提亮（浅色主题）以保证前景可读。",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 20.dp),
        )

        if (Build.VERSION.SDK_INT >= 31) {
            Section("动态取色（Material You，Android 12+）")
            ToggleRow("使用系统动态取色", dynamicColor) { s.setDynamicColor(it) }
        }

        Section("终端")
        ToggleRow("终端跟随应用主题", follow) { s.setTerminalFollowApp(it) }
        Text(
            "配对表：" + AppThemes.all.joinToString("；") { spec ->
                "${spec.label} → ${TerminalThemes.byId(spec.terminalLight).label}/${TerminalThemes.byId(spec.terminalDark).label}"
            } + "（浅/深）。手动选择终端配色会自动关闭跟随。",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 20.dp),
        )
    }
}

@Composable
private fun Section(title: String) {
    Text(
        title,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 8.dp),
    )
}

@Composable
private fun ToggleRow(title: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

/** Mini UI preview (top bar, host card, button, bottom capsule) rendered with the theme's real colours. */
@Composable
fun ThemePreviewCard(
    spec: AppThemeSpec,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit = {},
) {
    val dark = spec.darkOnly || com.yuy.ssh.ui.glass.LocalDarkScheme.current
    val cs = if (dark) spec.dark else spec.light
    val stops = if (dark) spec.wallpaper else spec.wallpaperLight
    val shape = RoundedCornerShape(20.dp)
    Column(
        modifier = modifier
            .clip(shape)
            .border(
                width = if (selected) 2.dp else 1.dp,
                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                shape = shape,
            )
            .clickable(onClick = onClick)
            .padding(8.dp),
    ) {
        // wallpaper + mini UI
        Box(
            Modifier
                .fillMaxWidth()
                .height(104.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(
                    if (stops.isEmpty()) Brush.linearGradient(listOf(cs.surface, cs.surface))
                    else Brush.linearGradient(stops)
                ),
        ) {
            Column(Modifier.fillMaxSize().padding(8.dp)) {
                // top bar
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("主机", color = cs.onSurface, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.weight(1f))
                    Box(Modifier.size(8.dp).clip(CircleShape).background(cs.primary))
                }
                Spacer(Modifier.height(6.dp))
                // host card (translucent glass look)
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(
                            if (!spec.glass) cs.surface
                            else if (dark) Color.White.copy(alpha = 0.10f) else Color.White.copy(alpha = 0.55f)
                        )
                        .border(1.dp, Color.White.copy(alpha = if (dark) 0.35f else 0.8f), RoundedCornerShape(10.dp))
                        .padding(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.size(18.dp).clip(RoundedCornerShape(7.dp)).background(cs.primary))
                    Spacer(Modifier.width(6.dp))
                    Column(Modifier.weight(1f)) {
                        Box(Modifier.fillMaxWidth(0.55f).height(4.dp).clip(RoundedCornerShape(2.dp)).background(cs.onSurface.copy(alpha = 0.8f)))
                        Spacer(Modifier.height(3.dp))
                        Box(Modifier.fillMaxWidth(0.8f).height(3.dp).clip(RoundedCornerShape(2.dp)).background(cs.onSurfaceVariant.copy(alpha = 0.6f)))
                    }
                }
                Spacer(Modifier.height(6.dp))
                // primary button + secondary chip
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier
                            .clip(RoundedCornerShape(50))
                            .background(Brush.linearGradient(listOf(cs.primary, cs.tertiary)))
                            .padding(horizontal = 8.dp, vertical = 3.dp)
                    ) { Text("连接", color = cs.onPrimary, fontSize = 8.sp) }
                    Spacer(Modifier.width(4.dp))
                    Box(
                        Modifier
                            .clip(RoundedCornerShape(50))
                            .background(Color.White.copy(alpha = 0.3f))
                            .padding(horizontal = 6.dp, vertical = 3.dp)
                    ) { Text("编辑", color = cs.onSurface, fontSize = 8.sp) }
                }
                Spacer(Modifier.weight(1f))
                // bottom capsule
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(12.dp)
                        .clip(RoundedCornerShape(50))
                        .background(
                            if (!spec.glass) cs.surface
                            else if (dark) Color.White.copy(alpha = 0.10f) else Color.White.copy(alpha = 0.5f)
                        )
                        .border(1.dp, Color.White.copy(alpha = if (dark) 0.3f else 0.7f), RoundedCornerShape(50)),
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(spec.label, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
            if (selected) {
                Text("已选", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
            }
        }
        Text(
            when {
                !spec.glass -> "纯色 · 无玻璃"
                spec.darkOnly -> "深色玻璃"
                else -> "浅/深玻璃"
            },
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
