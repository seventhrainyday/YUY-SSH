# 真机热修 — 终端页输入法遮挡 + 输入链路（v1.5.4）

真机（Redroid Android 13 x86_64）复现 + 修复。**除了已知的 inset 问题，还查出两个真因**。

## 问题与根因
1. **IME 弹出遮挡输入行 / 键盘栏**（已定位）：`enableEdgeToEdge()` + Manifest 无
   `windowSoftInputMode` + TerminalScreen 未处理 IME inset；Scaffold 的 innerPadding 只含导航栏。
   → 修：`terminalImeExtraPadding(imeBottom, navBottom) = max(0, ime - nav)` 作为 Column 底部 padding
   （不重复计导航栏）；Manifest `windowSoftInputMode="adjustResize"`。
2. **IME 打字完全没回显（真因，之前没发现）**：IME `commitText` 在主线程回调 →
   `keyboardHandler` → `onKeyboardInput` → JSch `outputStream.write()` →
   **`NetworkOnMainThreadException`**（被 `catch {}` 静默吞掉）。所以输入根本发不出去。
   → 修：SessionManager 统一写路径 `enqueueWrite()` 走单线程 executor（保序）；
   JschEngine catch 改 `Log.w("SshWrite", ...)` 不再无声；`sendSpecial`/postLoginCommand/自动片段同路径。
3. **MOTD 重复（截图里出现 3 次）**：重连时终端屏幕/scrollback 不清空 → 每次重连再登录
   就再打印一份 MOTD 叠在上面。→ 修：重连 attempt>0 时 `clearScreen()` + 写入 `ESC[3J` 清 scrollback。
4. **中文输入法（Gboard）在 TYPE_NULL 下只发 commitText、不发按键事件**（实测 logcat）：
   commitText 路径是 Gboard 的主输入通道，保留并加注释；用 compose 模式
   （`onComposeControllerAvailable` → 菜单「组合输入（中文）」）把 inputType 切到
   TYPE_CLASS_TEXT 后，Gboard 中文拼音候选条才出现（实测 拼音→你好→回车→`ran: 你好`）。
5. **resize 防抖**：IME 动画期间终端会连续上报尺寸 → `scheduleResize()` 350ms 防抖，
   只发一次 SSH window-change（服务端日志实测一次 `WINDOW_CHANGE`）。
   scroll 位置：`scrollbackPosition` 不随 snapshot 改变；库内只在 `scrollbackPosition==0` 时自动跟随底部。

## 真机验证（Redroid Android 13 x86_64，Gboard 13 中文拼音）
- 输入法弹出时：`demo@yuy:~$ ls`（未执行）和 片段/搜索/Ctrl/Alt/Esc/Tab 键盘栏都在键盘上方可见
  → `docs/screenshots/real-ime-typed.png`
- 回车后 `ran: ls` + 新提示符 → `docs/screenshots/real-ime-enter.png`
- 中文：拼音候选 你好 → 上屏 → 回车 `ran: 你好` → `real-ime-pinyin-candidates.png` / `real-ime-pinyin-committed.png`
- 服务端日志佐证：`RECV b'l'`, `RECV b's'`, `RECV b'\r'`, `RECV 你好`, 仅 1 次 `WINDOW_CHANGE`，重连后无 MOTD 叠加
- 测试用 SSH 服务：`/opt/data/workspace/yuy_test_sshd.py`（paramiko，`adb reverse tcp:2222`）

## 回归防护
- `TerminalImeInsetTest`：模拟 IME inset=900px / nav=48px，断言 KeyboardBar 底边 ≤ inset 顶边、
  最后一行终端文本在 KeyboardBar 之上（Robolectric 渲染）
- `./gradlew testDebugUnitTest` → 106 tests / 0 failed

## 未验 / 限制
- 只测了 **Gboard**；搜狗/百度/讯飞未测（Redroid 无 Google Play，仅装了 Gboard APK）
- 长按粘贴 / 切标签回来 / 菜单开关后输入 未逐项截图（逻辑路径同 commitText，已通过同一路径验证）
- Android 旧版（< API 30）的 adjustResize 行为未测

## 1.7.1 真机热修：终端文字左右/顶部被裁切
- 根因：`Terminal` 的 padding 在 `clip(RoundedCornerShape(20dp))` 之外，文字在终端内部仍按 (0,0) 贴边绘制，被圆角裁掉首尾字符与第一行顶部。
- 修复：termlib `Terminal(..., contentPadding: Dp)` / `TerminalWithAccessibility(..., contentPadding)` 在根 `Box` 上 `padding(contentPadding)` **置于 `onSizeChanged` 之前**，因此 `measuredWidth/Height` = 扣除内边距后的实际绘制区，`charsPerDimension` 计算出的 cols/rows 与实际可视行列一致（SSH window-change 同步）；字间距/行高/字号改变时按同一尺寸重算，不溢出。
- 应用侧：终端 `contentPadding = 10.dp`（活动窗与分屏右窗一致），外框 padding 降为 4dp/3dp。
- 键盘栏：单行模式增加 `navigationBarsPadding()`；单行只显示 Esc/Tab/方向键（排除 PgUp/PgDn/Home/End，二行模式或自定义顺序仍可用）。
- 状态：`./gradlew testDebugUnitTest` 149/0 通过；**Redroid Android 13 x86_64 复验通过**（`docs/screenshots/hotfix-1.7.1-terminal.png`）：MOTD 首行 `Welcome to yuy-test-sshd (MOTD line 1)` 的 W 完整、行尾 `1)` 完整，提示符 `demo@yuy:~$` 完整，键盘栏（Ctrl/Alt/Esc/Tab/方向键…）在系统导航条之上不重叠。
- 说明：之前自动化「点主机卡片没反应」并非 App bug，而是此前脚本误把文字输入了主机页搜索框，文本框处于选中态并弹出 Paste/Select all 菜单，吃掉了点击；清空搜索框后点击正常进入主机详情。
- 真机（物理手机，420dpi+）待用户复验。
- 回归测试：新增 `TerminalClipRegressionTest`（4 例：默认 / 行高 24sp / 字距 +2.5sp / 字距 -0.5sp + 小字号，80 列 `A…Z` 行断言墨迹全部落在 10dp 内边距内、不触边）；**注意**：真实 termlib `Terminal` 依赖 JNI `jni_cb_term`，Robolectric JVM 测试无法加载，故此测试验证的是布局契约（clip 在外、padding 在内 + 等宽 80 列文本），真机/模拟器由上面的截图验证覆盖。

## 1.7.1 期间：多输入法（模拟器）验证记录
- 模拟器已装 3 个输入法：AOSP LatinIME、Gboard、Trime v3.3.13（`com.osfans.trime/.ime.core.TrimeInputMethodService`，x86_64 release APK 从 GitHub 官方 release 下载安装，`ime enable/set` 生效）。
- **未解决问题**：把默认输入法切到 Trime 后进入终端，应用画面变为空白（只剩壁纸渐变；uiautomator 仅见时间，无 crash，MainActivity 仍 resumed）；切回 LatinIME 并 force-stop 重启后 UI 正常。怀疑是 Trime 键盘窗口覆盖/其 IME inset 异常导致布局塌陷；已加防御性 clamp（`imeExtra ≤ screenHeightDp − 240dp`），**未能解决**，根因待查。
- 结论：Gboard/LatinIME 下 IME 布局正常（见上文双子输入法记录 + 截图）；Trime 兼容性记为已知问题。

### Trime 空白问题追加诊断（1.7.1，未解决）
- `dumpsys input_method`：`mCurMethodId=com.osfans.trime/.ime.core.TrimeInputMethodService`，`mWindowVisible=true`，但 `Last computed insets: contentTopInsets=0 visibleTopInsets=0`（IME 未实际显示）；
- `dumpsys window windows`：无 Trime 窗口条目，仅 `com.yuy.ssh/MainActivity` `isVisible=true mObscured=false`；
- logcat：`InputMethodManager: showSoftInput() view=org.connectbot.terminal.ImeInputView ... 0,0-2,2 ... reason=SHOW_SOFT_INPUT_BY_INSETS_API`；uiautomator 里 Trime `inputArea` bounds 高度 0，且 `com.yuy.ssh` 的窗口子树全部 `Skipping invisible child ... visible=false`（所以画面空白）；
- 结论：无 crash；空白发生在 Trime 作为默认输入法、终端请求软键盘之后。根因未定（Trime 自身窗口高度 0 / 其窗口 inset 交互导致 Compose 窗口子树不可见）。切回 LatinIME + force-stop 重启即恢复。
- 下一步排查方向：在 `TerminalScreen` 去掉 `WindowInsets.ime` 手动 padding 试验；或分别在 hosts 页/设置页用 Trime 弹键盘（无 Terminal）复现，判断是 Trime 窗口问题还是 terminal ImeInputView 交互。
