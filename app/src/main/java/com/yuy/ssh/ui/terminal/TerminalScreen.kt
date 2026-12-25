package com.yuy.ssh.ui.terminal

import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.BackHandler
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.material3.Slider
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.clickable
import android.content.Context
import android.content.Intent
import kotlinx.coroutines.launch
import androidx.compose.foundation.border
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import org.connectbot.terminal.ComposeController
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.yuy.ssh.data.entity.SnippetEntity
import com.yuy.ssh.session.SessionManager
import com.yuy.ssh.ui.snippets.SnippetUtils
import com.yuy.ssh.ui.theme.TerminalThemes
import com.yuy.ssh.ui.theme.TerminalFonts
import kotlinx.coroutines.delay
import org.connectbot.terminal.TerminalSearchBridge
import org.connectbot.terminal.Terminal
import org.connectbot.terminal.SelectionController
import org.connectbot.terminal.TerminalCopyTools
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import android.widget.Toast

@Composable
fun TerminalScreen(
    onBack: () -> Unit,
    onOpenSftp: (Long) -> Unit = {},
    viewModel: TerminalViewModel = hiltViewModel(),
) {
    val sessions by viewModel.sessionList.collectAsStateWithLifecycle()
    val activeId by viewModel.activeId.collectAsStateWithLifecycle()
    val prompt by viewModel.hostKeyPrompt.collectAsStateWithLifecycle()
    val snippets by viewModel.snippets.collectAsStateWithLifecycle()
    val active = sessions.firstOrNull { it.id == activeId }
    var showSnippets by remember { mutableStateOf(false) }
    var snippetForPlaceholders by remember { mutableStateOf<String?>(null) }
    var snippetDanger by remember { mutableStateOf<String?>(null) }
    var showSearch by remember { mutableStateOf(false) }
    var showMenu by remember { mutableStateOf(false) }
    var showThemeDialog by remember { mutableStateOf(false) }
    var chromeVisible by remember { mutableStateOf(true) }
    // 1.7.5: immersive fullscreen (hide title bar + keyboard bar)
    var fullscreen by remember { mutableStateOf(false) }

    val terminalThemeId by viewModel.terminalThemeId.collectAsStateWithLifecycle()
    val terminalFontId by viewModel.terminalFontId.collectAsStateWithLifecycle()
    val cursorStyle by viewModel.terminalCursorStyle.collectAsStateWithLifecycle()
    val lineHeight by viewModel.terminalLineHeight.collectAsStateWithLifecycle()
    val boldBright by viewModel.terminalBoldBright.collectAsStateWithLifecycle()
    val letterSpacing by viewModel.terminalLetterSpacing.collectAsStateWithLifecycle()
    val mouseMode by viewModel.mouseMode.collectAsStateWithLifecycle()
    val recording by viewModel.recording.collectAsStateWithLifecycle()
    val logCtx = LocalContext.current
    var pendingLog by remember { mutableStateOf("") }
    val exportLog = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri ->
        if (uri != null) runCatching {
            logCtx.contentResolver.openOutputStream(uri)?.use { it.write(pendingLog.toByteArray()) }
        }
    }
    var showLetterSpacing by remember { mutableStateOf(false) }
    val bgOpaque by viewModel.terminalBgOpaque.collectAsStateWithLifecycle()
    val bgAlpha by viewModel.terminalBgAlpha.collectAsStateWithLifecycle()
    var showOpacity by remember { mutableStateOf(false) }
    var showLineHeight by remember { mutableStateOf(false) }
    val glassOnTerm = com.yuy.ssh.ui.glass.LocalGlassEnabled.current
    val termDark = com.yuy.ssh.ui.glass.LocalDarkScheme.current
    val termShape = RoundedCornerShape(26.dp)
    val cursorBlink by viewModel.terminalCursorBlink.collectAsStateWithLifecycle()
    val terminalImportedFont by viewModel.terminalImportedFontPath.collectAsStateWithLifecycle()
    val ctxForFont = LocalContext.current
    val termTypeface = remember(terminalFontId, terminalImportedFont) {
        TerminalFonts.typefaceFor(ctxForFont, terminalFontId, terminalImportedFont)
    }
    val terminalFontSp by viewModel.terminalFontSp.collectAsStateWithLifecycle()
    val keepScreenOn by viewModel.keepScreenOn.collectAsStateWithLifecycle()
    val keyboardTwoRows by viewModel.keyboardTwoRows.collectAsStateWithLifecycle()
    val keyboardKeyOrder by viewModel.keyboardKeyOrder.collectAsStateWithLifecycle()
    val haptics by viewModel.haptics.collectAsStateWithLifecycle()
    val termTheme = TerminalThemes.byId(terminalThemeId)

    val rootView = LocalView.current
    DisposableEffect(keepScreenOn) {
        rootView.keepScreenOn = keepScreenOn
        onDispose { rootView.keepScreenOn = false }
    }
    var searchBridge by remember { mutableStateOf<TerminalSearchBridge?>(null) }
    var composeController by remember { mutableStateOf<ComposeController?>(null) }
    var composeOn by remember { mutableStateOf(false) }

    // 1.7.3: copy enhancements state
    var selectionActive by remember { mutableStateOf(false) }
    var selectionController by remember { mutableStateOf<SelectionController?>(null) }
    var selectionMenuOpen by remember { mutableStateOf(false) }
    var clipboardHistoryOpen by remember { mutableStateOf(false) }
    var pendingPasteConfirm by remember { mutableStateOf<String?>(null) }
    // 1.13：文本选择页 + 保存/分享副本（长按进入选区，菜单在选区工具栏里）
    var sessionTextOpen by remember { mutableStateOf(false) }
    var pendingSaveText by remember { mutableStateOf<String?>(null) }
    val uiScope = androidx.compose.runtime.rememberCoroutineScope()
    var searchInitialQuery by remember { mutableStateOf<String?>(null) }
    val smartJoin by viewModel.copySmartJoin.collectAsStateWithLifecycle()
    val linkDetection by viewModel.linkDetectionEnabled.collectAsStateWithLifecycle()
    val clipHistoryEnabled by viewModel.clipboardHistoryEnabled.collectAsStateWithLifecycle()
    val clipboardHistory by viewModel.clipboardHistory.collectAsStateWithLifecycle()
    val clipboardMgr = LocalClipboardManager.current
    val toastCtx = LocalContext.current

    fun doCopyText(text: String, msg: String) {
        clipboardMgr.setText(AnnotatedString(text))
        viewModel.recordClipboard(text)
        Toast.makeText(toastCtx, msg, Toast.LENGTH_SHORT).show()
    }

    fun copyScreenText() {
        val b = searchBridge ?: return
        val text = TerminalCopyTools.smartJoin(
            b.lineTexts().takeLast(b.rows), b.cols, smartJoin, b.lineWraps().takeLast(b.rows),
        )
        if (text.isNotBlank()) doCopyText(text, "已复制当前屏")
    }

    fun copyAllText() {
        val b = searchBridge ?: return
        val text = TerminalCopyTools.smartJoin(b.lineTexts(), b.cols, smartJoin, b.lineWraps())
        if (text.isNotBlank()) doCopyText(text, "已复制全部会话")
    }

    fun copyLastOutputText() {
        val b = searchBridge ?: return
        val all = b.lineTexts()
        val out = TerminalCopyTools.extractLastCommandOutput(all)
        if (out != null) {
            doCopyText(TerminalCopyTools.smartJoin(out.split("\n"), b.cols, smartJoin), "已复制上一条命令输出")
        } else {
            doCopyText(
                TerminalCopyTools.smartJoin(all.takeLast(b.rows), b.cols, smartJoin, b.lineWraps().takeLast(b.rows)),
                "未识别到提示符，已复制当前屏",
            )
        }
    }

    fun sessionTextAll(): String =
        searchBridge?.let { TerminalCopyTools.smartJoin(it.lineTexts(), it.cols, smartJoin, it.lineWraps()) } ?: ""

    val saveCopyLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.CreateDocument("text/plain")
    ) { uri ->
        val text = pendingSaveText
        pendingSaveText = null
        if (uri != null && text != null) {
            uiScope.launch(kotlinx.coroutines.Dispatchers.IO) {
                val ok = runCatching {
                    toastCtx.contentResolver.openOutputStream(uri)?.use { it.write(text.toByteArray(Charsets.UTF_8)) }
                    true
                }.getOrDefault(false)
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                    Toast.makeText(toastCtx, if (ok) "已保存会话副本" else "保存失败", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    fun saveSessionCopy() {
        val t = sessionTextAll()
        if (t.isBlank()) { Toast.makeText(toastCtx, "终端内容为空", Toast.LENGTH_SHORT).show(); return }
        pendingSaveText = t
        val stamp = java.text.SimpleDateFormat("yyyyMMdd-HHmm", java.util.Locale.US).format(java.util.Date())
        runCatching { saveCopyLauncher.launch("yuy-session-$stamp.txt") }
    }

    fun shareText(t: String, title: String) {
        if (t.isBlank()) { Toast.makeText(toastCtx, "终端内容为空", Toast.LENGTH_SHORT).show(); return }
        uiScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            runCatching {
                val dir = java.io.File(toastCtx.cacheDir, "share").apply { mkdirs() }
                val stamp = java.text.SimpleDateFormat("yyyyMMdd-HHmm", java.util.Locale.US).format(java.util.Date())
                val f = java.io.File(dir, "yuy-session-$stamp.txt")
                f.writeText(t)
                val uri = androidx.core.content.FileProvider.getUriForFile(toastCtx, "${toastCtx.packageName}.fileprovider", f)
                val send = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_STREAM, uri)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                    runCatching { toastCtx.startActivity(Intent.createChooser(send, title)) }
                }
            }
        }
    }

    fun shareSessionCopy() = shareText(sessionTextAll(), "分享会话副本")


    fun pasteIntoTeminal(text: String) {
        if (text.contains('\n')) pendingPasteConfirm = text else viewModel.sendText(text)
    }

    fun pasteFromClipboard() {
        val clip = clipboardMgr.getText()?.text.orEmpty()
        if (clip.isEmpty()) Toast.makeText(toastCtx, "剪贴板为空", Toast.LENGTH_SHORT).show()
        else pasteIntoTeminal(clip)
    }

    val extraKeys = remember(keyboardKeyOrder) { TerminalKeys.extras(keyboardKeyOrder) }

    LaunchedEffect(sessions.isEmpty()) {
        if (sessions.isEmpty()) onBack()
    }

    // IME inset: the Scaffold's innerPadding already includes the navigation bar, so only add
    // the part of the IME inset that exceeds the nav bar (avoids a double bottom gap).
    val density = LocalDensity.current
    val imeBottomPx = WindowInsets.ime.getBottom(density)
    val navBottomPx = WindowInsets.navigationBars.getBottom(density)
    // Guard: some IMEs (e.g. Trime before its first-run setup) report an inset as tall as the
    // whole window (1232 px on a 1280 px screen). Reserving that much squeezes the terminal to
    // a single row (blank screen), so terminalImeExtraPadding ignores such values (returns 0).
    val windowHeightPx = rootView.height
    // Clamp: never let the IME inset squeeze the terminal column to zero height.
    val screenHeightDp = LocalConfiguration.current.screenHeightDp
    val maxImeExtra = (screenHeightDp - 240).coerceAtLeast(0).dp
    val imeExtra = minOf(
        terminalImeExtraPadding(imeBottomPx, navBottomPx, windowHeightPx),
        maxImeExtra,
    )
    val imeActive = imeExtra > 0.dp
    fun toggleIme() {
        val imm = toastCtx.getSystemService(Context.INPUT_METHOD_SERVICE) as android.view.inputmethod.InputMethodManager
        if (imeActive) {
            imm.hideSoftInputFromWindow(rootView.windowToken, 0)
        } else {
            val target = rootView.findFocus() ?: rootView
            target.requestFocus()
            imm.showSoftInput(target, android.view.inputmethod.InputMethodManager.SHOW_IMPLICIT)
        }
    }

    Column(
        modifier = Modifier.fillMaxSize()
            .background(if (glassOnTerm) Color.Transparent else MaterialTheme.colorScheme.background)
            .padding(bottom = imeExtra),
    ) {
        if (!fullscreen && chromeVisible) {
            Row(
                modifier = Modifier.fillMaxWidth().height(48.dp).padding(horizontal = 4.dp)
                    .then(
                        if (glassOnTerm) Modifier.clip(termShape)
                            .background(com.yuy.ssh.ui.glass.Glass.surfaceTint(termDark, false))
                            .border(1.dp, com.yuy.ssh.ui.glass.Glass.borderBrush(termDark), termShape)
                            .padding(horizontal = 4.dp, vertical = 4.dp)
                        else Modifier.padding(start = 4.dp, end = 4.dp, top = 4.dp, bottom = 4.dp)
                    ),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onBack, modifier = Modifier.size(40.dp)) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                }
                var sessionMenu by remember { mutableStateOf(false) }
                Box(modifier = Modifier.weight(1f)) {
                    Row(
                        modifier = Modifier.fillMaxWidth()
                            .clickable(enabled = sessions.size > 1) { sessionMenu = true }
                            .padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier.size(8.dp).clip(CircleShape)
                                .background(statusColor(active?.status)),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = active?.title ?: "终端",
                            style = MaterialTheme.typography.titleSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        if (sessions.size > 1) {
                            Text(
                                "  ${sessions.indexOfFirst { it.id == activeId } + 1}/${sessions.size} ▾",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        if (active?.status != ConnStatus.Connected) {
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = statusLabel(active?.status),
                                style = MaterialTheme.typography.labelSmall,
                                color = statusColor(active?.status),
                            )
                        }
                        if (activeId != null && activeId!! in recording) {
                            Text(
                                "  ● 录制中",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.error,
                            )
                        }
                    }
                    DropdownMenu(expanded = sessionMenu, onDismissRequest = { sessionMenu = false }) {
                        sessions.forEach { s ->
                            DropdownMenuItem(
                                text = { Text((if (s.id == activeId) "● " else "○ ") + s.title) },
                                onClick = { sessionMenu = false; viewModel.setActive(s.id) },
                            )
                        }
                        DropdownMenuItem(
                            text = { Text("新会话（同主机）") },
                            onClick = { sessionMenu = false; viewModel.newSessionForActive() },
                        )
                    }
                }
                Box {
                    IconButton(onClick = { showMenu = true }, modifier = Modifier.size(40.dp)) {
                        Icon(Icons.Filled.MoreVert, contentDescription = "菜单")
                    }
                    DropdownMenu(expanded = showMenu, onDismissRequest = { showMenu = false }) {
                        DropdownMenuItem(text = { Text("文件 (SFTP)") }, onClick = {
                            showMenu = false
                            active?.let { onOpenSftp(it.connectionId) }
                        })
                        DropdownMenuItem(text = { Text("命令片段") }, onClick = { showMenu = false; showSnippets = true })
                        DropdownMenuItem(text = { Text("搜索") }, onClick = { showMenu = false; showSearch = true })
                        DropdownMenuItem(text = { Text("复制当前屏") }, onClick = { showMenu = false; copyScreenText() })
                        DropdownMenuItem(text = { Text("复制全部会话") }, onClick = { showMenu = false; copyAllText() })
                        DropdownMenuItem(text = { Text("复制整个会话（选择文本）") }, onClick = { showMenu = false; sessionTextOpen = true })
                        DropdownMenuItem(text = { Text("复制上一条命令输出") }, onClick = { showMenu = false; copyLastOutputText() })
                        DropdownMenuItem(text = { Text("剪贴板历史…") }, onClick = { showMenu = false; clipboardHistoryOpen = true })
                        DropdownMenuItem(text = { Text("字号 +") }, onClick = { showMenu = false; viewModel.nudgeFont(1f) })
                        DropdownMenuItem(text = { Text("字号 −") }, onClick = { showMenu = false; viewModel.nudgeFont(-1f) })
                        DropdownMenuItem(text = { Text("终端主题…") }, onClick = { showMenu = false; showThemeDialog = true })
                        DropdownMenuItem(
                            text = { Text("光标样式：" + when (cursorStyle) { "underline" -> "下划线"; "bar" -> "竖线"; else -> "块" }) },
                            onClick = { showMenu = false; viewModel.cycleCursorStyle() },
                        )
                        DropdownMenuItem(
                            text = { Text("光标闪烁：" + if (cursorBlink) "开" else "关") },
                            onClick = { showMenu = false; viewModel.toggleCursorBlink() },
                        )
                        DropdownMenuItem(
                            text = { Text("粗体亮色：" + if (boldBright) "开" else "关") },
                            onClick = { showMenu = false; viewModel.toggleBoldBright() },
                        )
                        DropdownMenuItem(
                            text = { Text("鼠标模式：" + if (mouseMode) "开（触摸=点击）" else "关（选字/滚动）") },
                            onClick = { showMenu = false; viewModel.toggleMouseMode() },
                        )
                        DropdownMenuItem(
                            text = { Text(if (activeId != null && activeId!! in recording) "停止录制并导出…" else "开始录制会话日志") },
                            onClick = {
                                showMenu = false
                                val id0 = activeId
                                if (id0 != null) {
                                    if (id0 in recording) {
                                        pendingLog = viewModel.stopLogging(id0) ?: ""
                                        exportLog.launch("yuy-session-" + System.currentTimeMillis() / 1000 + ".log")
                                    } else {
                                        viewModel.startLogging(id0)
                                    }
                                }
                            },
                        )
                        DropdownMenuItem(
                            text = { Text("终端背景不透明：" + if (bgOpaque) "开" else "关") },
                            onClick = { showMenu = false; viewModel.toggleTerminalBgOpaque() },
                        )
                        DropdownMenuItem(
                            text = { Text("背景透明度…") },
                            onClick = { showMenu = false; showOpacity = true },
                        )
                        DropdownMenuItem(
                            text = { Text("行高…（%.2f×）".format(lineHeight)) },
                            onClick = { showMenu = false; showLineHeight = true },
                        )
                        DropdownMenuItem(
                            text = { Text("字间距…（%.2f em）".format(letterSpacing)) },
                            onClick = { showMenu = false; showLetterSpacing = true },
                        )
                        DropdownMenuItem(
                            text = { Text(if (keepScreenOn) "关闭屏幕常亮" else "保持屏幕常亮") },
                            onClick = { showMenu = false; viewModel.setKeepScreenOn(!keepScreenOn) },
                        )
                        DropdownMenuItem(
                            text = { Text(if (keyboardTwoRows) "键盘栏：单行" else "键盘栏：两行") },
                            onClick = { showMenu = false; viewModel.setKeyboardTwoRows(!keyboardTwoRows) },
                        )
                        DropdownMenuItem(
                            text = { Text(if (composeOn) "组合输入（中文）：开" else "组合输入（中文）：关") },
                            onClick = {
                                showMenu = false
                                composeController?.let {
                                    it.toggleComposeMode()
                                    composeOn = !composeOn
                                }
                            },
                        )
                        DropdownMenuItem(
                            text = { Text(if (fullscreen) "退出全屏" else "全屏") },
                            onClick = { showMenu = false; fullscreen = !fullscreen },
                        )
                        DropdownMenuItem(text = { Text("新会话（同主机）") }, onClick = { showMenu = false; viewModel.newSessionForActive() })
                        DropdownMenuItem(text = { Text("立即重连") }, onClick = {
                            showMenu = false
                            activeId?.let { viewModel.reconnectNow(it) }
                        })
                        DropdownMenuItem(text = { Text("断开连接") }, onClick = {
                            showMenu = false
                            activeId?.let { viewModel.closeSession(it) }
                        })
                    }
                }
                IconButton(onClick = { chromeVisible = false }, modifier = Modifier.size(40.dp)) {
                    Icon(Icons.Filled.KeyboardArrowUp, contentDescription = "收起顶栏")
                }
            }
        } else if (!fullscreen) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(onClick = { chromeVisible = true }) { Text("▾ 显示工具栏") }
                Spacer(Modifier.weight(1f))
                Text(
                    statusLabel(active?.status),
                    style = MaterialTheme.typography.labelSmall,
                    color = statusColor(active?.status),
                )
            }
        }

        // ---- 1.13.1: selection toolbar（长按进入选区后出现：复制 / 全选 / 分享 / 菜单）----
        if (selectionActive) {
            Row(
                modifier = Modifier.fillMaxWidth()
                    .background(MaterialTheme.colorScheme.primaryContainer)
                    .padding(horizontal = 4.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val toolbarActions = SelectionToolbarModel.actions
                TextButton(onClick = {
                    val text = selectionController?.selectedText().orEmpty()
                    if (text.isNotEmpty()) doCopyText(text, "已复制选区")
                    selectionController?.clearSelection()
                }) { Text(toolbarActions[0], style = MaterialTheme.typography.labelMedium) }
                TextButton(onClick = { selectionController?.selectAll() }) {
                    Text(toolbarActions[1], style = MaterialTheme.typography.labelMedium)
                }
                TextButton(onClick = {
                    val text = selectionController?.selectedText().orEmpty()
                    if (text.isNotEmpty()) {
                        shareText(text, "分享选区")
                        selectionController?.clearSelection()
                    }
                }) { Text(toolbarActions[2], style = MaterialTheme.typography.labelMedium) }
                Box {
                    TextButton(onClick = { selectionMenuOpen = true }) {
                        Text(toolbarActions[3] + " ▾", style = MaterialTheme.typography.labelMedium)
                    }
                    DropdownMenu(expanded = selectionMenuOpen, onDismissRequest = { selectionMenuOpen = false }) {
                        val menuItems = SelectionToolbarModel.menuActions
                        DropdownMenuItem(
                            text = { Text(menuItems[0]) },
                            onClick = {
                                selectionMenuOpen = false
                                sessionTextOpen = true
                            },
                        )
                        DropdownMenuItem(
                            text = { Text(menuItems[1]) },
                            onClick = {
                                selectionMenuOpen = false
                                selectionController?.clearSelection()
                                copyAllText()
                            },
                        )
                        DropdownMenuItem(
                            text = { Text(menuItems[2]) },
                            onClick = {
                                selectionMenuOpen = false
                                selectionController?.clearSelection()
                                pasteFromClipboard()
                            },
                        )
                        DropdownMenuItem(
                            text = { Text(menuItems[3] + "…") },
                            onClick = {
                                selectionMenuOpen = false
                                saveSessionCopy()
                            },
                        )
                        DropdownMenuItem(
                            text = { Text(SelectionToolbarModel.keepScreenOnLabel(keepScreenOn)) },
                            onClick = {
                                selectionMenuOpen = false
                                viewModel.setKeepScreenOn(!keepScreenOn)
                            },
                        )
                        DropdownMenuItem(
                            text = { Text(menuItems[5]) },
                            onClick = {
                                selectionMenuOpen = false
                                activeId?.let { viewModel.clearTerminal(it) }
                                selectionController?.clearSelection()
                            },
                        )
                    }
                }
                Spacer(Modifier.weight(1f))
                IconButton(onClick = { selectionController?.clearSelection() }, modifier = Modifier.size(36.dp)) {
                    Text("✕", style = MaterialTheme.typography.labelLarge)
                }
            }
            BackHandler(enabled = selectionActive) { selectionController?.clearSelection() }
        }

        // ---- connection status banner ----
        val bannerVisible = active?.status == ConnStatus.Connecting ||
            active?.status == ConnStatus.Reconnecting ||
            active?.status == ConnStatus.Disconnected
        AnimatedVisibility(
            visible = bannerVisible,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut(),
        ) {
            when (active?.status) {
                ConnStatus.Connecting -> ConnectingBanner()
                ConnStatus.Reconnecting -> ReconnectingBanner(
                    retryAtMs = active.retryAtMs,
                    retryCount = active.retryCount,
                    onNow = { activeId?.let { viewModel.reconnectNow(it) } },
                    onCancel = { activeId?.let { viewModel.cancelReconnect(it) } },
                )
                ConnStatus.Disconnected -> DisconnectedBanner(
                    error = active.error,
                    onReconnect = { activeId?.let { viewModel.reconnectNow(it) } },
                )
                else -> {}
            }
        }

        if (composeOn) {
            Text(
                "组合输入：输入法先组合（如拼音选词），回车提交到终端",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 2.dp),
            )
        }
        val emulator = activeId?.let { viewModel.emulatorFor(it) }
        val activeUi = sessions.firstOrNull { it.id == activeId }
        val secondSession = sessions.firstOrNull { it.id != activeId }
        val wideSplit = LocalConfiguration.current.screenWidthDp >= 720 && secondSession != null
        if (emulator != null) {
            Row(Modifier.weight(1f).fillMaxWidth()) {
            Box(Modifier.weight(1f).fillMaxHeight()) {
            Terminal(
                terminalEmulator = emulator,
                typeface = termTypeface,
                lineHeightScale = lineHeight,
                letterSpacingEm = letterSpacing,
                contentPadding = 8.dp,
                modifier = Modifier.fillMaxSize()
                    .padding(horizontal = 6.dp, vertical = 4.dp)
                    .then(com.yuy.ssh.ui.glass.Glass.shadowFor(RoundedCornerShape(16.dp)))
                    .then(
                        if (glassOnTerm) Modifier.clip(RoundedCornerShape(16.dp))
                            .border(1.dp, com.yuy.ssh.ui.glass.Glass.borderBrush(termDark), RoundedCornerShape(16.dp))
                        else Modifier.clip(RoundedCornerShape(16.dp))
                    ),
                backgroundColor = if (glassOnTerm) Color.Transparent else termTheme.background,
                foregroundColor = termTheme.foreground,
                initialFontSize = terminalFontSp.sp,
                minFontSize = (terminalFontSp - 4f).coerceAtLeast(6f).sp,
                maxFontSize = (terminalFontSp + 18f).sp,
                selectionBackgroundColor = termTheme.selection,
                selectionForegroundColor = termTheme.foreground,
                cursorColor = termTheme.cursor,
                keyboardEnabled = true,
                onSearchBridgeAvailable = { searchBridge = it },
                onComposeControllerAvailable = { composeController = it },
                onSelectionControllerAvailable = { selectionController = it },
                onSelectionActiveChanged = { selectionActive = it },
                onSearchSelection = { q -> searchInitialQuery = q; showSearch = true },
                linkDetectionEnabled = linkDetection,
                smartJoinEnabled = smartJoin,
                onTextCopied = { viewModel.recordClipboard(it) },
                onPinchFontSize = { viewModel.setTerminalFontSp(it) },
                onSessionTextRequested = { sessionTextOpen = true },
            )
            val mouseId = activeId
            if (mouseMode && mouseId != null) {
                Box(
                    Modifier.matchParentSize().pointerInput(mouseId, emulator) {
                        detectTapGestures { off ->
                            val dim = emulator.dimensions
                            val cols = dim.columns.coerceAtLeast(1)
                            val rows = dim.rows.coerceAtLeast(1)
                            val c = (off.x / size.width * cols).toInt() + 1
                            val r = (off.y / size.height * rows).toInt() + 1
                            viewModel.sendMouseClick(mouseId, c, r)
                        }
                    }
                )
            }
            if (fullscreen) {
                // 1.7.5: floating exit button + slide-down-from-top-edge to leave fullscreen
                Box(
                    modifier = Modifier.align(Alignment.TopEnd).padding(8.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color.Black.copy(alpha = 0.5f))
                        .clickable { fullscreen = false }
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                ) {
                    Text("退出全屏", color = Color.White, style = MaterialTheme.typography.labelSmall)
                }
                Box(
                    modifier = Modifier.align(Alignment.TopCenter).fillMaxWidth().height(22.dp)
                        .zIndex(2f)
                        .pointerInput(Unit) {
                            detectVerticalDragGestures { _, dragAmount ->
                                if (dragAmount < -6f) fullscreen = false
                            }
                        },
                )
            }
            }
            if (wideSplit && secondSession != null) {
                val em2 = viewModel.emulatorFor(secondSession.id)
                if (em2 != null) {
                    Box(Modifier.weight(1f).fillMaxHeight()) {
                        Terminal(
                            terminalEmulator = em2,
                            typeface = termTypeface,
                            lineHeightScale = lineHeight,
                            letterSpacingEm = letterSpacing,
                            contentPadding = 8.dp,
                            modifier = Modifier.fillMaxSize()
                                .padding(horizontal = 6.dp, vertical = 4.dp)
                                .then(com.yuy.ssh.ui.glass.Glass.shadowFor(RoundedCornerShape(16.dp)))
                                .then(
                                    if (glassOnTerm) Modifier.clip(RoundedCornerShape(16.dp))
                                        .border(1.dp, com.yuy.ssh.ui.glass.Glass.borderBrush(termDark), RoundedCornerShape(16.dp))
                                    else Modifier.clip(RoundedCornerShape(16.dp))
                                ),
                            backgroundColor = if (glassOnTerm) Color.Transparent else termTheme.background,
                            foregroundColor = termTheme.foreground,
                            initialFontSize = terminalFontSp.sp,
                            minFontSize = (terminalFontSp - 4f).coerceAtLeast(6f).sp,
                            maxFontSize = (terminalFontSp + 18f).sp,
                            selectionBackgroundColor = termTheme.selection,
                            selectionForegroundColor = termTheme.foreground,
                            cursorColor = termTheme.cursor,
                            keyboardEnabled = false,
                            showSoftKeyboard = false,
                            onSessionTextRequested = { sessionTextOpen = true },
                        )
                        Box(Modifier.matchParentSize().clickable { viewModel.setActive(secondSession.id) })
                    }
                }
            }
            }
            LaunchedEffect(terminalThemeId) {
                // apply the full scheme (ANSI + default fg/bg) to EVERY live session
                viewModel.applyTerminalTheme(terminalThemeId)
            }

            val id = activeId
            if (!fullscreen) KeyboardBar(
                ctrlArmed = active?.ctrlArmed ?: false,
                altArmed = active?.altArmed ?: false,
                onToggleCtrl = { if (id != null) viewModel.toggleCtrl(id) },
                onToggleAlt = { if (id != null) viewModel.toggleAlt(id) },
                onSpecial = { seq -> if (id != null) viewModel.sendSpecial(id, seq) },
                onOpenSnippets = { showSnippets = true },
                onOpenSearch = { showSearch = true },
                twoRows = keyboardTwoRows,
                extras = extraKeys,
                haptics = haptics,
                imeVisible = imeActive,
                onToggleIme = { toggleIme() },
            )
        } else {
            Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                Text("没有活动会话", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }

    prompt?.let { p ->
        HostKeyDialog(
            prompt = p,
            onAccept = { viewModel.answerHostKey(true) },
            onReject = { viewModel.answerHostKey(false) },
        )
    }

    if (showSnippets) {
        SnippetPickerDialog(
            snippets = snippets,
            onDismiss = { showSnippets = false },
            onPick = { command ->
                showSnippets = false
                when {
                    SnippetUtils.placeholders(command).isNotEmpty() -> snippetForPlaceholders = command
                    SnippetUtils.isDangerous(command) -> snippetDanger = command
                    else -> viewModel.sendSnippet(command)
                }
            },
        )
    }

    snippetForPlaceholders?.let { cmd ->
        SnippetPlaceholderDialog(
            command = cmd,
            onDismiss = { snippetForPlaceholders = null },
            onConfirm = { values ->
                val rendered = SnippetUtils.render(cmd, values)
                snippetForPlaceholders = null
                if (SnippetUtils.isDangerous(rendered)) snippetDanger = rendered else viewModel.sendSnippet(rendered)
            },
        )
    }
    snippetDanger?.let { cmd ->
        AlertDialog(
            onDismissRequest = { snippetDanger = null },
            title = { Text("危险命令确认") },
            text = { Text("即将发送：\n$cmd\n\n此命令可能造成破坏，确认发送？") },
            confirmButton = {
                TextButton(onClick = { viewModel.sendSnippet(cmd); snippetDanger = null }) {
                    Text("确认发送", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = { snippetDanger = null }) { Text("取消") } },
        )
    }

    if (showSearch) {
        TerminalSearchDialog(
            bridge = searchBridge,
            onDismiss = { showSearch = false; searchInitialQuery = null },
            initialQuery = searchInitialQuery ?: "",
        )
    }

    // 1.7.3: local clipboard history (last 20 copies) — tap to re-copy or paste into the terminal.
    if (clipboardHistoryOpen) {
        AlertDialog(
            onDismissRequest = { clipboardHistoryOpen = false },
            title = { Text("剪贴板历史（${clipboardHistory.size}/20）") },
            text = {
                if (clipboardHistory.isEmpty()) {
                    Text("暂无记录")
                } else {
                    Column(Modifier.height(320.dp).verticalScroll(rememberScrollState())) {
                        clipboardHistory.forEach { entry ->
                            Column(Modifier.padding(vertical = 2.dp)) {
                                Text(
                                    entry.take(200).replace("\n", " ⏎ "),
                                    style = MaterialTheme.typography.bodySmall,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Row {
                                    TextButton(onClick = {
                                        clipboardMgr.setText(AnnotatedString(entry))
                                        Toast.makeText(toastCtx, "已复制", Toast.LENGTH_SHORT).show()
                                    }) { Text("复制") }
                                    TextButton(onClick = {
                                        clipboardHistoryOpen = false
                                        pasteIntoTeminal(entry)
                                    }) { Text("粘贴到终端") }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { clipboardHistoryOpen = false }) { Text("关闭") } },
            dismissButton = { TextButton(onClick = { viewModel.clearClipboardHistory() }) { Text("清空") } },
        )
    }

    // 1.7.3: multi-line paste confirmation (single-line pastes go straight through)
    if (sessionTextOpen) {
        SessionTextDialog(
            text = sessionTextAll(),
            onDismiss = { sessionTextOpen = false },
            onCopy = { s ->
                if (s.isNotBlank()) doCopyText(s, "已复制所选文本")
                sessionTextOpen = false
            },
        )
    }
    pendingPasteConfirm?.let { txt ->
        AlertDialog(
            onDismissRequest = { pendingPasteConfirm = null },
            title = { Text("粘贴多行文本？") },
            text = {
                Text(
                    "即将向终端粘贴 ${txt.count { it == '\n' } + 1} 行文本：\n\n" +
                        txt.take(300) + if (txt.length > 300) "…" else "",
                )
            },
            confirmButton = {
                TextButton(onClick = { viewModel.sendText(txt); pendingPasteConfirm = null }) { Text("粘贴") }
            },
            dismissButton = { TextButton(onClick = { pendingPasteConfirm = null }) { Text("取消") } },
        )
    }

    if (showLetterSpacing) {
        AlertDialog(
            onDismissRequest = { showLetterSpacing = false },
            title = { Text("终端字间距") },
            text = {
                Column {
                    Text("当前 %.2f em（正数更松，负数更紧）".format(letterSpacing))
                    Slider(
                        value = letterSpacing,
                        onValueChange = { viewModel.setTerminalLetterSpacing(it) },
                        valueRange = -0.05f..0.25f,
                    )
                }
            },
            confirmButton = { TextButton(onClick = { showLetterSpacing = false }) { Text("完成") } },
        )
    }
    if (showLineHeight) {
        AlertDialog(
            onDismissRequest = { showLineHeight = false },
            title = { Text("终端行高") },
            text = {
                Column {
                    Text("当前 %.2f×（越大行距越松）".format(lineHeight))
                    Slider(
                        value = lineHeight,
                        onValueChange = { viewModel.setTerminalLineHeight(it) },
                        valueRange = 0.9f..1.6f,
                    )
                }
            },
            confirmButton = { TextButton(onClick = { showLineHeight = false }) { Text("完成") } },
        )
    }
    if (showOpacity) {
        AlertDialog(
            onDismissRequest = { showOpacity = false },
            title = { Text("终端背景透明度") },
            text = {
                Column {
                    Text("当前 %.0f%%（越低越透出壁纸渐变）".format(bgAlpha * 100))
                    Slider(
                        value = bgAlpha,
                        onValueChange = { viewModel.setTerminalBgAlpha(it) },
                        valueRange = 0.35f..1f,
                    )
                }
            },
            confirmButton = { TextButton(onClick = { showOpacity = false }) { Text("完成") } },
        )
    }
    if (showThemeDialog) {
        val previewState = remember { mutableStateOf(terminalThemeId) }
        TerminalThemePickerDialog(
            currentId = terminalThemeId,
            previewId = previewState.value,
            onPreview = { id ->
                previewState.value = id
                viewModel.applyTerminalTheme(id) // live preview on all sessions
            },
            onConfirm = { id ->
                viewModel.setTerminalTheme(id)
                showThemeDialog = false
            },
            onCancel = {
                viewModel.applyTerminalTheme(terminalThemeId) // restore
                showThemeDialog = false
            },
        )
    }

}

@Composable
private fun ConnectingBanner() {
    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 2.dp)) {
        Text("正在连接…", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
    }
}

@Composable
private fun ReconnectingBanner(retryAtMs: Long?, retryCount: Int, onNow: () -> Unit, onCancel: () -> Unit) {
    val secs = rememberCountdownSeconds(retryAtMs)
    Surface(color = MaterialTheme.colorScheme.surfaceVariant, modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "连接断开，${secs} 秒后自动重连（第 $retryCount 次）",
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.labelMedium,
            )
            TextButton(onClick = onNow) { Text("立即重连") }
            TextButton(onClick = onCancel) { Text("取消") }
        }
    }
}

@Composable
private fun DisconnectedBanner(error: String?, onReconnect: () -> Unit) {
    Surface(color = MaterialTheme.colorScheme.errorContainer, modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "已断开" + (error?.let { " · $it" } ?: ""),
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onErrorContainer,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            TextButton(onClick = onReconnect) { Text("重连") }
        }
    }
}

@Composable
private fun rememberCountdownSeconds(targetMs: Long?): Int {
    var now by remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(targetMs) {
        if (targetMs == null) return@LaunchedEffect
        while (true) {
            now = System.currentTimeMillis()
            if (now >= targetMs) break
            delay(250)
        }
    }
    if (targetMs == null) return 0
    return RetryCountdown.secondsUntil(targetMs, now)
}

@Composable
private fun TerminalThemeDialog(currentId: String, onPick: (String) -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("终端主题") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                TerminalThemes.all.forEach { t ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = (if (t.id == currentId) "● " else "○ ") + t.label,
                            style = MaterialTheme.typography.bodyLarge,
                            color = if (t.id == currentId) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f),
                        )
                        Box(
                            modifier = Modifier
                                .size(18.dp)
                                .clip(CircleShape)
                                .background(t.background),
                        )
                        Box(
                            modifier = Modifier
                                .padding(start = 4.dp)
                                .size(18.dp)
                                .clip(CircleShape)
                                .background(t.foreground),
                        )
                        TextButton(onClick = { onPick(t.id) }) { Text("选择") }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("关闭") } },
    )
}

private fun statusLabel(status: ConnStatus?): String = when (status) {
    null, ConnStatus.Idle -> "待连接"
    ConnStatus.Connecting -> "连接中…"
    ConnStatus.Connected -> "已连接"
    ConnStatus.Reconnecting -> "重新连接中…"
    ConnStatus.Disconnected -> "已断开"
}

@Composable
private fun statusColor(status: ConnStatus?): Color = when (status) {
    ConnStatus.Connected -> MaterialTheme.colorScheme.primary
    ConnStatus.Disconnected -> MaterialTheme.colorScheme.error
    else -> MaterialTheme.colorScheme.onSurfaceVariant
}

@Composable
private fun SessionTabs(
    sessions: List<SessionManager.SessionUi>,
    activeId: String?,
    onSelect: (String) -> Unit,
    onClose: (String) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 8.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        sessions.forEach { s ->
            val active = s.id == activeId
            Surface(
                onClick = { onSelect(s.id) },
                shape = MaterialTheme.shapes.small,
                color = if (active) MaterialTheme.colorScheme.primaryContainer
                else if (com.yuy.ssh.ui.glass.LocalGlassEnabled.current)
                    com.yuy.ssh.ui.glass.Glass.surfaceTint(com.yuy.ssh.ui.glass.LocalDarkScheme.current, false)
                else MaterialTheme.colorScheme.surfaceVariant,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(start = 10.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(statusColor(s.status)),
                    )
                    Text(
                        text = s.title,
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(start = 6.dp).widthIn(max = 140.dp),
                    )
                    IconButton(
                        onClick = { onClose(s.id) },
                        modifier = Modifier.size(32.dp),
                    ) {
                        Icon(
                            Icons.Filled.Close,
                            contentDescription = "关闭会话",
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SnippetPickerDialog(
    snippets: List<SnippetEntity>,
    onDismiss: () -> Unit,
    onPick: (String) -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("命令片段") },
        text = {
            if (snippets.isEmpty()) {
                Text("还没有片段。到「工具 → 命令片段」里新建。", color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    snippets.groupBy { it.category.ifBlank { "未分类" } }.forEach { (cat, list) ->
                        Text(cat, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                        list.forEach { s ->
                            TextButton(onClick = { onPick(s.command) }, modifier = Modifier.fillMaxWidth()) {
                                Column(modifier = Modifier.fillMaxWidth()) {
                                    Text(s.title, style = MaterialTheme.typography.bodyMedium)
                                    Text(
                                        s.command,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontFamily = FontFamily.Monospace,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("关闭") } },
    )
}

/** 1.13：键盘栏（默认两行大键；可切换单行；附加键来自设置里的自定义列表）。 */
@Composable
private fun KeyboardBar(
    ctrlArmed: Boolean,
    altArmed: Boolean,
    onToggleCtrl: () -> Unit,
    onToggleAlt: () -> Unit,
    onSpecial: (String) -> Unit,
    onOpenSnippets: () -> Unit,
    onOpenSearch: () -> Unit,
    twoRows: Boolean = true,
    extras: List<BarKey> = emptyList(),
    haptics: Boolean = true,
    imeVisible: Boolean = false,
    onToggleIme: () -> Unit = {},
) {
    val handle: (BarKey) -> Unit = { k ->
        when (k.action) {
            TerminalKeys.ACTION_CTRL -> onToggleCtrl()
            TerminalKeys.ACTION_ALT -> onToggleAlt()
            TerminalKeys.ACTION_SNIPPETS -> onOpenSnippets()
            TerminalKeys.ACTION_IME -> onToggleIme()
            else -> k.seq?.let(onSpecial)
        }
    }
    val isActive: (BarKey) -> Boolean = { k ->
        (k.action == TerminalKeys.ACTION_CTRL && ctrlArmed) || (k.action == TerminalKeys.ACTION_ALT && altArmed)
    }
    Column(
        modifier = Modifier.fillMaxWidth()
            .then(if (imeVisible) Modifier else Modifier.navigationBarsPadding())
            .padding(horizontal = 6.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        if (twoRows) {
            if (extras.isNotEmpty()) {
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    extras.forEach { k ->
                        BarKeyButton(k.label, active = isActive(k), haptics = haptics, modifier = Modifier.height(40.dp)) { handle(k) }
                    }
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TerminalKeys.ROW1.forEach { k ->
                    BarKeyButton(k.label, active = isActive(k), haptics = haptics, modifier = Modifier.weight(1f).height(44.dp)) { handle(k) }
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TerminalKeys.ROW2.forEach { k ->
                    BarKeyButton(k.label, active = isActive(k), haptics = haptics, modifier = Modifier.weight(1f).height(44.dp)) { handle(k) }
                }
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TerminalKeys.singleRowKeys(extras.map { it.label }).forEach { k ->
                    BarKeyButton(k.label, active = isActive(k), haptics = haptics, modifier = Modifier.height(40.dp)) { handle(k) }
                }
            }
        }
    }
}

@Composable
private fun BarKeyButton(
    label: String,
    active: Boolean,
    haptics: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val haptic = LocalHapticFeedback.current
    val cs = MaterialTheme.colorScheme
    val dark = com.yuy.ssh.ui.glass.LocalDarkScheme.current
    val glass = com.yuy.ssh.ui.glass.LocalGlassEnabled.current
    val shape = RoundedCornerShape(12.dp)
    val bg = if (active) cs.primaryContainer
    else if (glass) com.yuy.ssh.ui.glass.Glass.surfaceTint(dark, false)
    else cs.surfaceVariant
    val fg = if (active) cs.onPrimaryContainer else cs.onSurface
    val borderColor = if (active) cs.primary.copy(alpha = 0.6f) else Color.White.copy(alpha = if (dark) 0.30f else 0.85f)
    Box(
        modifier = modifier
            .widthIn(min = 40.dp)
            .clip(shape).background(bg).border(1.dp, borderColor, shape)
            .clickable {
                if (haptics) runCatching { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
                onClick()
            }
            .padding(horizontal = 2.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            style = MaterialTheme.typography.labelMedium,
            fontSize = if (label.length >= 5) 10.sp else 12.sp,
            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
            color = fg,
            maxLines = 1,
            softWrap = false,
        )
    }
}

@Composable
private fun HostKeyDialog(
    prompt: HostKeyPrompt,
    onAccept: () -> Unit,
    onReject: () -> Unit,
) {
    val changed = prompt.existing != null
    AlertDialog(
        onDismissRequest = onReject,
        title = { Text(if (changed) "⚠ 主机指纹已变更" else "确认主机指纹") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("${prompt.info.host}:${prompt.info.port}  (${prompt.info.keyType})")
                Text(
                    text = prompt.info.sha256Fingerprint,
                    fontFamily = FontFamily.Monospace,
                    style = MaterialTheme.typography.bodySmall,
                )
                if (changed) {
                    Text("之前的指纹：", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error)
                    Text(
                        text = prompt.existing?.sha256Fingerprint ?: "",
                        fontFamily = FontFamily.Monospace,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                    Text(
                        "指纹发生变化，可能存在中间人攻击。除非你确认服务器已重装，否则请拒绝。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                } else {
                    Text(
                        "首次连接此主机。请核对上面的指纹后再决定是否信任。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        },
        confirmButton = { TextButton(onClick = onAccept) { Text(if (changed) "仍然信任" else "信任并继续") } },
        dismissButton = { TextButton(onClick = onReject) { Text("拒绝") } },
    )
}

@Composable
private fun SnippetPlaceholderDialog(
    command: String,
    onDismiss: () -> Unit,
    onConfirm: (Map<String, String>) -> Unit,
) {
    val names = SnippetUtils.placeholders(command)
    val values = remember(command) { mutableStateMapOf<String, String>().apply { names.forEach { put(it, "") } } }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("填充变量") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(command, fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.labelSmall)
                names.forEach { n ->
                    OutlinedTextField(
                        value = values[n] ?: "",
                        onValueChange = { values[n] = it },
                        label = { Text(n) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        },
        confirmButton = { TextButton(onClick = { onConfirm(values.toMap()) }) { Text("发送") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
    )
}

/**
 * Extra bottom padding for the terminal when the IME is open: the Scaffold innerPadding
 * already accounts for the navigation bar, so only the part of the IME inset above it
 * is added (prevents a double bottom gap).
 *
 * [windowHeightPx] guards against IMEs that report an inset as tall as the whole window
 * (e.g. Trime before its first-run setup reports 1232 px on a 1280 px window). Reserving
 * that much would squeeze the terminal to one row (blank screen), so such a value is
 * ignored (returns 0). Pass 0 (default) to disable the guard.
 */
@Composable
fun terminalImeExtraPadding(
    imeBottomPx: Int,
    navBottomPx: Int,
    windowHeightPx: Int = 0,
): androidx.compose.ui.unit.Dp {
    val density = LocalDensity.current
    if (imeBottomPx <= 0) return 0.dp
    if (windowHeightPx > 0 && imeBottomPx > windowHeightPx * 4 / 5) return 0.dp
    return with(density) { (imeBottomPx - navBottomPx).coerceAtLeast(0).toDp() }
}

/** 1.13：「复制（整个会话）」文本选择页 —— 整个 scrollback 以可选文本呈现（系统选择手柄）。 */
@Composable
private fun SessionTextDialog(
    text: String,
    onDismiss: () -> Unit,
    onCopy: (String) -> Unit,
) {
    var tvRef by remember { mutableStateOf<android.widget.TextView?>(null) }
    val textColor = MaterialTheme.colorScheme.onSurface.toArgb()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("选择文本（整个会话）") },
        text = {
            androidx.compose.ui.viewinterop.AndroidView(
                modifier = Modifier.fillMaxWidth().heightIn(min = 160.dp, max = 420.dp),
                factory = { ctx ->
                    val tv = android.widget.TextView(ctx).apply {
                        setTextIsSelectable(true)
                        typeface = android.graphics.Typeface.MONOSPACE
                        textSize = 11f
                        setTextColor(textColor)
                        setText(text, android.widget.TextView.BufferType.SPANNABLE)
                        setPadding(8, 8, 8, 8)
                    }
                    android.widget.ScrollView(ctx).apply { addView(tv) }.also { tvRef = tv }
                },
            )
        },
        confirmButton = {
            TextButton(onClick = {
                val tv = tvRef
                val a = tv?.selectionStart ?: -1
                val b = tv?.selectionEnd ?: -1
                val sel = if (a >= 0 && b > a && b <= text.length) text.substring(a, b) else null
                onCopy(sel ?: text)
            }) { Text("复制所选") }
        },
        dismissButton = {
            Row {
                TextButton(onClick = {
                    tvRef?.let { tv ->
                        (tv.text as? android.text.Spannable)?.let { sp ->
                            android.text.Selection.setSelection(sp, 0, sp.length)
                        }
                    }
                }) { Text("全选") }
                TextButton(onClick = onDismiss) { Text("取消") }
            }
        },
    )
}
