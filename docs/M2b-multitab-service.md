# M2b — 多标签 / 前台服务保活 / 自动重连

## 1. 会话模型提升到应用级单例：`SessionManager`（@Singleton）
- 会话不再随 ViewModel 生死：`TerminalViewModel` 变薄，只代理 `SessionManager`
- 一个连接 = 一个标签页（按 connectionId 作会话 id）；`openOrActivate` 已存在则仅激活，否则新建
- `SessionUi`(id, connectionId, title, status, error, ctrlArmed, altArmed) 经 StateFlow 暴露
- `activeId` / `hostKeyPrompt` 也通过 StateFlow 暴露给 UI
- 连接循环 `runSessionLoop`：连接→`signal.await()` 等到断开→**自动重连**（最多 3 次，退避 2s×次数）；
  用户主动关闭（userClosed）不重连
- 移除了旧 `TerminalUiState`；`ConnStatus` 增加 `Reconnecting`

## 2. 多标签 UI（TerminalScreen）
- 顶部会话页签（可横向滚动）：点击切换 active，X 关闭标签（`closeSession`）
- 活动标签绑定 `Terminal(emulator)`；切换标签即切换 emulator
- 所有标签关闭 → 自动返回上一页
- 键盘栏/粘贴/修饰键都按活动会话 id 路由；Ctrl/Alt 粘滞标志按会话保存

## 3. 前台服务保活：`SessionService`
- 有会话 → `ContextCompat.startForegroundService`；无会话 → `stopService`
- `startForeground(..., FOREGROUND_SERVICE_TYPE_SPECIAL_USE)`（API 34+），低重要性通知常驻
- Manifest：新增权限 `FOREGROUND_SERVICE` / `FOREGROUND_SERVICE_SPECIAL_USE` / `POST_NOTIFICATIONS`，
      `<service foregroundServiceType="specialUse">` + `PROPERTY_SPECIAL_USE_FGS_SUBTYPE=ssh_session_keepalive`

## 4. 测试 / 验收
```
./gradlew assembleDebug        # BUILD SUCCESSFUL
./gradlew testDebugUnitTest    # 16 tests, 0 failures（引擎/指纹/加密/DAO 回归全绿）
```
APK: 38 MB, sha256 `51bc1d5c…4a94eab`

说明：`SessionManager`/`SessionService` 依赖 Android（Context、TerminalEmulator JNI、前台服务），
纯 JVM 单测无法覆盖；其底层 SSH 引擎逻辑已由 `JschEngineIntegrationTest`（进程内 SSH 服务器）验证。
前台服务/多标签/自动重连属真机行为，需你 `adb install` 后实测（切后台 10 分钟回来是否存活或自动重连）。

## 5. 剩余（M3）
- 私钥认证（Ed25519/RSA/ECDSA 生成与导入）、keyboard-interactive
- 多级 ProxyJump、SOCKS5/HTTP 代理
- （可选）终端内搜索
