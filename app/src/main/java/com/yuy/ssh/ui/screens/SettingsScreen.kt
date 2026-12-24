package com.yuy.ssh.ui.screens

import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material.icons.Icons
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.background
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.yuy.ssh.ui.lock.canUseBiometric
import com.yuy.ssh.backup.IdentityConflict
import com.yuy.ssh.ui.theme.TerminalThemes
import com.yuy.ssh.ui.theme.ThemeMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun SettingsScreen(
    onOpenAppearance: () -> Unit = {},
    onOpenSync: () -> Unit = {},
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val themeMode by viewModel.themeMode.collectAsStateWithLifecycle()
    val terminalThemeId by viewModel.terminalThemeId.collectAsStateWithLifecycle()
    val terminalFontId by viewModel.terminalFontId.collectAsStateWithLifecycle()
    val osc52 by viewModel.osc52Enabled.collectAsStateWithLifecycle()
    val copySmartJoin by viewModel.copySmartJoin.collectAsStateWithLifecycle()
    val linkDetectionEnabled by viewModel.linkDetectionEnabled.collectAsStateWithLifecycle()
    val clipboardHistoryEnabled by viewModel.clipboardHistoryEnabled.collectAsStateWithLifecycle()
    val terminalFontSp by viewModel.terminalFontSp.collectAsStateWithLifecycle()
    val keepScreenOn by viewModel.keepScreenOn.collectAsStateWithLifecycle()
    val keyboardTwoRows by viewModel.keyboardTwoRows.collectAsStateWithLifecycle()
    val keyboardKeyOrder by viewModel.keyboardKeyOrder.collectAsStateWithLifecycle()
    var keyCustomDialog by remember { mutableStateOf(false) }
    val updateUi by viewModel.update.collectAsStateWithLifecycle()
    val updateCheckOnStart by viewModel.updateCheckOnStart.collectAsStateWithLifecycle()
    val lockTimeoutSeconds by viewModel.lockTimeoutSeconds.collectAsStateWithLifecycle()
    val secureScreen by viewModel.secureScreen.collectAsStateWithLifecycle()
    val clearClipboardOnBg by viewModel.clearClipboardOnBg.collectAsStateWithLifecycle()
    val expiryReminderEnabled by viewModel.expiryReminderEnabled.collectAsStateWithLifecycle()
    val lockEnabled by viewModel.lockEnabled.collectAsStateWithLifecycle()
    val biometricEnabled by viewModel.biometricEnabled.collectAsStateWithLifecycle()
    val hasPin by viewModel.hasPin.collectAsStateWithLifecycle()
    val syncStatus by viewModel.syncStatus.collectAsStateWithLifecycle()
    val syncSummary = if (!syncStatus.configured) "端到端加密 · 未配置"
        else com.yuy.ssh.ui.sync.syncStateText(syncStatus)
    val message by viewModel.message.collectAsStateWithLifecycle()
    val importSummary by viewModel.importSummary.collectAsStateWithLifecycle()

    val ctx = LocalContext.current
    val activity = ctx as? FragmentActivity
    val biometricAvailable = remember { activity?.let { canUseBiometric(it) } ?: false }
    val versionName = remember {
        runCatching { ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName }.getOrNull() ?: ""
    }
    val scope = rememberCoroutineScope()

    var themeDialog by remember { mutableStateOf(false) }
    var lockTimeoutDialog by remember { mutableStateOf(false) }
    var termThemeDialog by remember { mutableStateOf(false) }
    var fontDialog by remember { mutableStateOf(false) }
    val fontPick = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.OpenDocument()
    ) { uri -> if (uri != null) viewModel.importTerminalFont(uri) }
    var pinDialog by remember { mutableStateOf(false) }
    var pendingEnable by remember { mutableStateOf(false) }
    var exportDialog by remember { mutableStateOf(false) }
    var sshDialog by remember { mutableStateOf(false) }
    var pendingExportPw by remember { mutableStateOf<String?>(null) }
    var pendingImportPayload by remember { mutableStateOf<String?>(null) }
    var importPassDialog by remember { mutableStateOf(false) }
    var importConflictDialog by remember { mutableStateOf(false) }
    var pendingImportPw by remember { mutableStateOf<String?>(null) }

    val notifPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted -> if (granted) viewModel.setExpiryReminder(true) }

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/octet-stream"),
    ) { uri ->
        val pw = pendingExportPw
        if (uri != null && pw != null) viewModel.exportToUri(pw, uri)
        pendingExportPw = null
    }
    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val text = withContext(Dispatchers.IO) {
                    ctx.contentResolver.openInputStream(uri)?.use { it.readBytes().toString(Charsets.UTF_8) }
                } ?: ""
                if (text.isNotBlank()) {
                    pendingImportPayload = text
                    importPassDialog = true
                }
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 2.dp),
    ) {
        Text(
            "设置",
            style = MaterialTheme.typography.headlineMedium,
            modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 2.dp),
        )

        SettingsGroup("外观") {
            SettingsRow("外观与壁纸", "外观页") { onOpenAppearance() }
            SettingsRow("主题模式", themeLabel(themeMode)) { themeDialog = true }
        }

        SettingsGroup("终端") {
            SettingsRow("终端配色", TerminalThemes.byId(terminalThemeId).label) { termThemeDialog = true }
            SettingsRow("终端字体", com.yuy.ssh.ui.theme.TerminalFonts.labelFor(terminalFontId)) { fontDialog = true }
            SettingsRow("导入字体（TTF / OTF）", "选文件") { fontPick.launch(arrayOf("*/*")) }
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("字号", modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                TextButton(onClick = { viewModel.changeFontSize(-1f) }) { Text("−") }
                Text("${terminalFontSp.toInt()} sp", style = MaterialTheme.typography.bodyMedium)
                TextButton(onClick = { viewModel.changeFontSize(1f) }) { Text("+") }
            }
            SettingsSwitch("保持屏幕常亮", keepScreenOn) { viewModel.setKeepScreenOn(it) }
            SettingsSwitch("键盘栏两行（大键，默认）", keyboardTwoRows) { viewModel.setKeyboardTwoRows(it) }
            SettingsRow(
                "自定义键盘栏按键",
                if (keyboardKeyOrder.isEmpty()) "默认（无附加键）" else "${keyboardKeyOrder.size} 个附加键",
            ) { keyCustomDialog = true }
            SettingsRow("恢复默认键盘栏", "两行大键 + 无附加键") { viewModel.resetKeyboardDefaults() }
        }

        SettingsGroup("安全") {
            SettingsSwitch("启用应用锁", lockEnabled) { want ->
                if (want) {
                    if (hasPin) viewModel.setLockEnabled(true) else {
                        pendingEnable = true
                        pinDialog = true
                    }
                } else {
                    viewModel.setLockEnabled(false)
                }
            }
            SettingsSwitch("指纹解锁", biometricEnabled, enabled = biometricAvailable) { viewModel.setBiometricEnabled(it) }
            if (!biometricAvailable) {
                Text(
                    "此设备不支持或未录入指纹",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 20.dp),
                )
            }
            SettingsRow(if (hasPin) "修改 PIN" else "设置 PIN", "") { pendingEnable = false; pinDialog = true }
            SettingsRow("锁定时长", lockTimeoutLabel(lockTimeoutSeconds)) { lockTimeoutDialog = true }
            SettingsSwitch("防止截屏", secureScreen) { viewModel.setSecureScreen(it) }
            SettingsSwitch("切后台清空剪贴板", clearClipboardOnBg) { viewModel.setClearClipboardOnBg(it) }
            SettingsSwitch("允许远程写入剪贴板（OSC 52）", osc52) { viewModel.setOsc52Enabled(it) }
            Text(
                "默认关闭。开启后 tmux/vim 等远程程序可把文本（如复制的内容）直接写入手机剪贴板；仅在你信任所连接的服务器时开启。",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 2.dp),
            )
            SettingsSwitch("复制时智能拼接（折行拼回一行）", copySmartJoin) { viewModel.setCopySmartJoin(it) }
            Text(
                "复制时自动去掉行尾空白、剥离 ANSI 转义，并把被终端宽度折断的行按列宽拼回一行。",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 2.dp),
            )
            SettingsSwitch("识别可点元素（URL / IP / 路径 / 提交哈希）", linkDetectionEnabled) { viewModel.setLinkDetectionEnabled(it) }
            Text(
                "终端输出里的链接、IPv4/IPv6、文件路径、git commit hash 自动加下划线，点按弹出「打开链接 / 复制 / 分享」。",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 2.dp),
            )
            SettingsSwitch("剪贴板历史（仅本地，最近 20 条）", clipboardHistoryEnabled) { viewModel.setClipboardHistoryEnabled(it) }
            if (clipboardHistoryEnabled) {
                SettingsRow("清空剪贴板历史", "") { viewModel.clearClipboardHistory() }
            }
            SettingsSwitch("到期提醒（提前 7 天）", expiryReminderEnabled) { want ->
                if (want && android.os.Build.VERSION.SDK_INT >= 33 &&
                    androidx.core.content.ContextCompat.checkSelfPermission(ctx, android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED
                ) {
                    notifPermLauncher.launch(android.Manifest.permission.POST_NOTIFICATIONS)
                } else {
                    viewModel.setExpiryReminder(want)
                }
            }
            if (expiryReminderEnabled) {
                val granted = android.os.Build.VERSION.SDK_INT < 33 ||
                    androidx.core.content.ContextCompat.checkSelfPermission(ctx, android.Manifest.permission.POST_NOTIFICATIONS) ==
                    android.content.pm.PackageManager.PERMISSION_GRANTED
                if (!granted) {
                    Text(
                        "未授予通知权限：到期提醒不会出现。点上面的开关重新授权，或到系统设置 → 应用 → 通知 中开启。",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(horizontal = 20.dp),
                    )
                } else {
                    Text(
                        "已启用：WorkManager 每天检查一次（重启后自动恢复）；点通知可直达该主机详情。",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 20.dp),
                    )
                }
            }
        }

        SettingsGroup("数据") {
            SettingsRow("导出配置（加密）", "选择保存位置") { exportDialog = true }
            SettingsRow("导入配置（加密）", "从文件导入") { importLauncher.launch(arrayOf("*/*")) }
            SettingsRow("同步（WebDAV）", syncSummary) { onOpenSync() }
            SettingsRow("导入 ssh_config", "") { sshDialog = true }
            SettingsRow("导出诊断包", "脱敏，不含密码/私钥") { viewModel.exportDiagnostics() }
        }

        SettingsGroup("关于") {
            SettingsRow("添加主屏幕小部件", "收藏 / 最近主机") {
                val mgr = android.appwidget.AppWidgetManager.getInstance(ctx)
                val provider = android.content.ComponentName(ctx, com.yuy.ssh.widget.HostsWidgetReceiver::class.java)
                if (mgr.isRequestPinAppWidgetSupported) {
                    mgr.requestPinAppWidget(provider, null, null)
                } else {
                    android.widget.Toast.makeText(ctx, "当前桌面不支持一键添加小部件", android.widget.Toast.LENGTH_SHORT).show()
                }
            }
            SettingsRow("版本", versionName) {}
            SettingsRow("检查更新", if (updateUi.checking) "检查中…" else "GitHub Release") { viewModel.checkUpdate() }
            SettingsSwitch("启动时静默检查更新", updateCheckOnStart) { viewModel.setUpdateCheckOnStart(it) }
            // 1.13：更新结果面板（有新版才显示摘要 + 大小 + 下载安装）
            val ud = updateUi.decision
            if (ud != null && ud.hasUpdate) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 6.dp),
                ) {
                    val asset = ud.asset
                    val sizeText = asset?.let { " · APK ${"%.1f".format(java.util.Locale.US, it.size / 1024.0 / 1024.0)} MB（${it.name}）" } ?: " · 无匹配 ABI 安装包"
                    Text(
                        "新版本 ${ud.info?.versionName ?: ""}" + sizeText,
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    val notes = com.yuy.ssh.update.UpdateChecker.summarizeNotes(ud.info?.notes.orEmpty())
                    if (notes.isNotBlank()) {
                        Text(
                            notes,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 4.dp),
                        )
                    }
                    if (updateUi.downloading) {
                        val frac = if (updateUi.progressTotal > 0) (updateUi.progressDone.toFloat() / updateUi.progressTotal) else 0f
                        androidx.compose.material3.LinearProgressIndicator(
                            progress = { frac.coerceIn(0f, 1f) },
                            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                        )
                        Text(
                            "已下载 ${updateUi.progressDone / 1024} KB / ${updateUi.progressTotal / 1024} KB",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (!updateUi.downloading && asset != null) {
                        TextButton(onClick = { viewModel.downloadUpdate() }) {
                            Text(if (updateUi.apkReady) "重新下载并安装" else "下载并安装")
                        }
                    }
                }
            }
            updateUi.message?.let { msg ->
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        msg,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = { viewModel.dismissUpdateMessage() }) { Text("知道了") }
                }
            }
            message?.let {
                Text(
                    it,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp),
                )
            }
        }
        }

    if (keyCustomDialog) {
        KeyCustomDialog(
            order = keyboardKeyOrder,
            onSave = { viewModel.setKeyboardKeyOrder(it); keyCustomDialog = false },
            onReset = { viewModel.resetKeyboardDefaults(); keyCustomDialog = false },
            onDismiss = { keyCustomDialog = false },
        )
    }

    if (lockTimeoutDialog) {
        OptionDialog(
            title = "锁定时长",
            options = listOf("立即" to 0, "1 分钟" to 60, "5 分钟" to 300),
            selected = lockTimeoutSeconds,
            onDismiss = { lockTimeoutDialog = false },
            onPick = { viewModel.setLockTimeout(it); lockTimeoutDialog = false },
        )
    }
    if (themeDialog) {
        OptionDialog(
            title = "主题模式",
            options = ThemeMode.entries.map { themeLabel(it) to it },
            selected = themeMode,
            onDismiss = { themeDialog = false },
            onPick = { viewModel.setThemeMode(it); themeDialog = false },
        )
    }
    if (fontDialog) {
        val fontId by viewModel.terminalFontId.collectAsStateWithLifecycle()
        OptionDialog(
            title = "终端字体",
            options = com.yuy.ssh.ui.theme.TerminalFonts.all.map { it.label to it.id } +
                listOf("已导入字体" to com.yuy.ssh.ui.theme.TerminalFonts.IMPORTED_ID),
            selected = fontId,
            onDismiss = { fontDialog = false },
            onPick = { viewModel.setTerminalFontId(it); fontDialog = false },
        )
    }
    if (termThemeDialog) {
        com.yuy.ssh.ui.terminal.TerminalThemePickerDialog(
            currentId = terminalThemeId,
            onConfirm = { viewModel.setTerminalThemeManual(it); termThemeDialog = false },
            onCancel = { termThemeDialog = false },
        )
    }
    if (pinDialog) {
        PinSetDialog(
            onDismiss = { pinDialog = false; pendingEnable = false },
            onSet = { pin ->
                viewModel.setPin(pin)
                if (pendingEnable) viewModel.setLockEnabled(true)
                pendingEnable = false
                pinDialog = false
            },
        )
    }
    if (exportDialog) {
        PassphraseDialog(
            title = "导出配置（设置口令）",
            onDismiss = { exportDialog = false },
            onConfirm = { pw ->
                exportDialog = false
                pendingExportPw = pw
                exportLauncher.launch("yuy-ssh-backup.enc")
            },
        )
    }
    if (importPassDialog) {
        PassphraseDialog(
            title = "导入配置（输入口令）",
            onDismiss = { importPassDialog = false; pendingImportPayload = null },
            onConfirm = { pw ->
                pendingImportPw = pw
                importPassDialog = false
                importConflictDialog = true
            },
        )
    }
    if (importConflictDialog) {
        OptionDialog(
            title = "密钥同名冲突",
            options = listOf(
                "跳过（推荐，不覆盖）" to IdentityConflict.SKIP,
                "改名保存" to IdentityConflict.RENAME,
                "覆盖现有" to IdentityConflict.OVERWRITE,
            ),
            selected = IdentityConflict.SKIP,
            onDismiss = { importConflictDialog = false },
            onPick = { c ->
                val pw = pendingImportPw
                val payload = pendingImportPayload
                importConflictDialog = false
                pendingImportPw = null
                pendingImportPayload = null
                if (pw != null && payload != null) viewModel.import(pw, payload, c)
            },
        )
    }
    importSummary?.let { s ->
        AlertDialog(
            onDismissRequest = viewModel::clearImportSummary,
            title = { Text("导入完成") },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text("连接：${s.connections}")
                    Text("片段：${s.snippets}")
                    Text("已知主机：${s.knownHosts}")
                    Text("代理：${s.proxies}")
                    Text("端口转发：${s.portForwards}")
                    Text("密钥：${s.identities}")
                    if (s.warnings.isNotEmpty()) {
                        Text(
                            "警告（${s.warnings.size}）",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.padding(top = 6.dp),
                        )
                        s.warnings.forEach { w ->
                            Text("• $w", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = viewModel::clearImportSummary) { Text("好") } },
        )
    }
    if (sshDialog) {
        SshConfigDialog(
            onDismiss = { sshDialog = false },
            onConfirm = { text -> viewModel.importSshConfig(text); sshDialog = false },
        )
    }
}

private fun lockTimeoutLabel(s: Int): String = when (s) {
    0 -> "立即"
    60 -> "1 分钟"
    300 -> "5 分钟"
    else -> "$s 秒"
}

private fun themeLabel(mode: ThemeMode): String = when (mode) {
    ThemeMode.SYSTEM -> "跟随系统"
    ThemeMode.LIGHT -> "浅色"
    ThemeMode.DARK -> "深色"
}

@Composable
private fun SettingsGroup(title: String, content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    Text(
        text = title,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 6.dp, bottom = 2.dp),
    )
    com.yuy.ssh.ui.glass.GlassCard(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
        Column(Modifier.fillMaxWidth().padding(vertical = 2.dp), content = content)
    }
}

@Composable
private fun RowDivider() {
    Box(
        Modifier.padding(start = 20.dp, end = 20.dp).fillMaxWidth().height(1.dp)
            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f))
    )
}

@Composable
private fun SectionHeader(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 4.dp),
    )
}

@Composable
private fun SettingsRow(title: String, value: String = "", onClick: () -> Unit) {
    Column(Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp)
                .clickable(onClick = onClick)
                .padding(horizontal = 20.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(title, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
            if (value.isNotEmpty()) {
                Text(value, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.width(4.dp))
            }
            Icon(
                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                modifier = Modifier.size(18.dp),
            )
        }
        RowDivider()
    }
}

@Composable
private fun SettingsSwitch(title: String, checked: Boolean, enabled: Boolean = true, onChange: (Boolean) -> Unit) {
    Column(Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth().height(50.dp).padding(horizontal = 20.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(title, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
            Switch(checked = checked, enabled = enabled, onCheckedChange = onChange)
        }
        RowDivider()
    }
}

@Composable
private fun <T> OptionDialog(
    title: String,
    options: List<Pair<String, T>>,
    selected: T,
    onDismiss: () -> Unit,
    onPick: (T) -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                options.forEach { (label, value) ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onPick(value) }
                            .padding(vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = (if (value == selected) "● " else "○ ") + label,
                            style = MaterialTheme.typography.bodyLarge,
                            color = if (value == selected) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("关闭") } },
    )
}

@Composable
private fun PinSetDialog(onDismiss: () -> Unit, onSet: (String) -> Unit) {
    var pin by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("设置 PIN") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = pin,
                    onValueChange = { pin = it.filter(Char::isDigit).take(12) },
                    label = { Text("PIN（4-12 位数字）") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = confirm,
                    onValueChange = { confirm = it.filter(Char::isDigit).take(12) },
                    label = { Text("确认 PIN") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth(),
                )
                error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                when {
                    pin.length < 4 -> error = "PIN 至少 4 位"
                    pin != confirm -> error = "两次输入不一致"
                    else -> onSet(pin)
                }
            }) { Text("保存") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
    )
}

@Composable
private fun PassphraseDialog(title: String, onDismiss: () -> Unit, onConfirm: (String) -> Unit) {
    var pw by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = pw,
                onValueChange = { pw = it },
                label = { Text("口令") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = {
            TextButton(onClick = { if (pw.isNotEmpty()) onConfirm(pw) }) { Text("确定") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
    )
}

@Composable
private fun SshConfigDialog(onDismiss: () -> Unit, onConfirm: (String) -> Unit) {
    var text by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("导入 ssh_config") },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                label = { Text("粘贴 ~/.ssh/config 内容") },
                modifier = Modifier.fillMaxWidth().heightIn(min = 100.dp, max = 200.dp),
            )
        },
        confirmButton = {
            TextButton(onClick = { if (text.isNotBlank()) onConfirm(text) }) { Text("导入") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
    )
}

/** 1.13：键盘栏附加键自定义（增删 + 排序；候选来自 TerminalKeys.EXTRA_CATALOG）。 */
@Composable
private fun KeyCustomDialog(
    order: List<String>,
    onSave: (List<String>) -> Unit,
    onReset: () -> Unit,
    onDismiss: () -> Unit,
) {
    var sel by remember(order) { mutableStateOf(com.yuy.ssh.ui.terminal.TerminalKeys.normalize(order)) }
    val catalog = com.yuy.ssh.ui.terminal.TerminalKeys.EXTRA_CATALOG
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("键盘栏附加键") },
        text = {
            Column(modifier = Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
                Text("已选（按显示顺序，两行模式下显示为顶部一行；单行模式接在中间）", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (sel.isEmpty()) {
                    Text("（无）", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(vertical = 4.dp))
                }
                sel.forEachIndexed { i, label ->
                    Row(modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(label, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                        TextButton(onClick = { if (i > 0) sel = sel.toMutableList().also { val m = it; val t = m[i - 1]; m[i - 1] = m[i]; m[i] = t } }, enabled = i > 0) { Text("↑") }
                        TextButton(onClick = { if (i < sel.lastIndex) sel = sel.toMutableList().also { val m = it; val t = m[i + 1]; m[i + 1] = m[i]; m[i] = t } }, enabled = i < sel.lastIndex) { Text("↓") }
                        TextButton(onClick = { sel = sel - label }) { Text("移除") }
                    }
                }
                RowDivider()
                Text("可添加", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp))
                catalog.filter { it.label !in sel }.chunked(4).forEach { row ->
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        row.forEach { k ->
                            TextButton(onClick = { sel = sel + k.label }, contentPadding = PaddingValues(horizontal = 6.dp)) { Text(k.label) }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { onSave(sel) }) { Text("保存") } },
        dismissButton = {
            Row {
                TextButton(onClick = onReset) { Text("恢复默认") }
                TextButton(onClick = onDismiss) { Text("取消") }
            }
        },
    )
}
