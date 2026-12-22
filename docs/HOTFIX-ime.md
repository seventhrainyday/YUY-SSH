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
