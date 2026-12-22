# M2 — SSH 引擎 + 终端（M2a：已交付部分）

## 0. 先决条件：工具链大升级（因为 termlib 要求现代栈）
termlib 0.3.15 要求 compileSdk 37 / Kotlin 2.4.21 / Compose BOM 2026.09 / AGP 9.x，和 M1 的栈差几代。
经你确认（选 A）后升级：
- JDK 21 (Temurin) / Gradle 9.9.4 / AGP 9.5.3
- Kotlin 2.4.21（经 `org.jetbrains.kotlin.plugin.compose` 对齐；AGP 9 内置 Kotlin，移除 `kotlin.android` 插件）
- KSP 2.3.16, Hilt 2.61, Compose BOM 2026.09.00, room 2.8.5, navigation 2.10.2, activity-compose 1.13.1
- compileSdk / targetSdk 37, minSdk 26, SDK platform android-37.0/37.1 + build-tools 37.0.0

## 1. SSH 引擎（`com.pocketssh.ssh`，纯 JVM，无 Android 依赖）
- `JschEngine`（mwiede/jsch 2.28.9，BSD）：打开 PTY shell，`xterm-256color`，**服务器输出→onOutput**，输入 `write()`，`resize()`，keepalive（serverAlive 30s×3）
- 主机密钥：自定义 `HostKeyRepository` → 计算 SHA-256 指纹（`SHA256:base64`，无 padding），回调 `HostKeyVerifier`（同步，可阻塞等 UI），拒绝则抛 `HostKeyRejectedException` 中断连接
- `SshAuth`：Password（M2a）；PrivateKey 结构已留（M3 接线）
- `HostKeys`：`fingerprintSha256()`、`parseKeyType()`（解析 SSH wire 格式密钥类型）

## 2. 主机指纹 TOFU（`known_hosts` 表 + Dao）
- `KnownHostEntity(host, port, keyType, sha256Fingerprint, addedAt)`，AppDatabase v2
- `TerminalViewModel.hostKeyVerifier`：已知且一致→放行；未知→弹窗确认后入库；**已记录但变了→强警告弹窗**（红色，措辞提示可能中间人）

## 3. 终端 UI（termlib 0.3.15，Compose 原生）
- `TerminalViewModel`：创建 `TerminalEmulator`（onKeyboardInput→SSH、onResize→PTY resize），IO 线程连接，状态流（待连接/连接中/已连接/已断开 + 错误）
- `TerminalScreen`：顶栏(标题/状态)、`Terminal()` 组件（真彩色+中文宽字符由 termlib 提供）、**键盘栏**（Esc/Tab/Ctrl/Alt/方向/PgUp/PgDn/Home/End/符号；Ctrl/Alt 为粘滞修饰键）
- 连接列表点击→终端页路由（`terminal?connectionId=..`，隐藏底部导航）

## 4. 测试（`./gradlew testDebugUnitTest` → 16 passed, 0 failed）
- `HostKeysTest`（3）：从 wire blob 解析 keyType、乱码健壮性、指纹格式/确定性
- `JschEngineIntegrationTest`（3，**进程内 Apache MINA SSHD 服务器**，纯 JVM）：连接+密码认证+主机密钥捕获+RSA 类型+PTY 回显 ECHO；错误密码失败；拒绝主机密钥中止连接
- `CipherRoundTripTest`(4) / `ConnectionDaoTest`(5, Robolectric) / `ScaffoldSanityTest`(1)：M1 回归仍绿

## 5. 构建 / 验收
```
./gradlew assembleDebug        # BUILD SUCCESSFUL
./gradlew testDebugUnitTest    # 16 tests, 0 failures
```
APK: app/build/outputs/apk/debug/app-debug.apk（38 MB，含 termlib/libvterm native）
sha256: fbf0dfe2d3f0b40a3cc1eb629036f9a032e1d9b9f52c32993c7dd3e6a27f0a68
运行时依赖 162 坐标，全部宽松许可，无 copyleft。

## 6. 待办（M2b / M3，按原计划继续）
- **M2b**：多标签多会话、前台服务保活（`specialUse` FGS + 通知）、断线自动重连、终端内搜索/选区复制核对
- **M3**：私钥认证（Ed25519/RSA/ECDSA，生成与导入）、keyboard-interactive、多级 ProxyJump、SOCKS5/HTTP 代理
- 验收（真机，沙箱无法代验）：密码/IPv6/NAT 非标端口各连一台；vim/htop/tmux 显示；中文复制无乱码；切后台 10 分钟不断/能重连
```
