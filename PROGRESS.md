# YUY-SSH PROGRESS（新会话先读这个）

## 当前状态（2026-12-23）
- 仓库：`/opt/data/workspace/pocketssh`，remote `github.com/seventhrainyday/YUY-SSH`，分支 `main`，最新提交见 `git log -1`（文档提交后）。
- 版本：**1.13.2 / versionCode 46**（恢复「复制整个会话（选择文本）」入口 + 命名统一。1.13.1 / versionCode 45（真机三修：严格折行拼接 / 默认双行键盘栏 / 长按选区回归。1.13.0 / versionCode 44（延迟探测修正 + 拖拽排序 + 检查更新 + 长按菜单/文本选择 + 键盘栏重做。1.12.1 / versionCode 43：6D 补完：本地栏 SAF + 语法高亮 + 小部件片段动作；已发 GitHub Release v1.12.1。1.12.0 / 42：6D：SFTP 双栏 + 小部件片段 + 性能对比。1.11.0 / 41：6C。1.10.0 / versionCode 40：阶段六 6B：WebDAV 同步 + 6A 三个遗留。1.9.1 / 39：6A 第二批。1.9.0 / 38：6A 认证中心。1.8.2 / 37：阴影令牌。1.8.0 / 35：收尾轮 —— Trime 三步复查通过；多输入法矩阵（LatinIME/Trime/百度 已测项、搜狗未测）；六类连接 Debian/跳板/SOCKS5/NAT ✓、HTTP ⚠、Alpine/IPv6 未测；版本 1.8.0 + tag。1.7.5：终端页沉浸化 + 设置页密度 —— 顶栏合并 48dp 一条（返回/状态点+主机名/会话下拉/菜单/收起）、终端区边距 6dp/4dp 圆角 16dp、contentPadding 8dp、键盘栏按键 36dp + 4dp 内边距（单行常按键，搜索移入菜单，溢出横向滚动+右缘渐隐）、默认字号 12→9sp（竖屏 47→60 列）、双指捏合调字号并持久化、全屏模式（菜单→全屏，悬浮钮/顶边上滑退出）；设置：全局底部留白按 Scaffold 实际底栏高 +12dp（原 72dp+24dp 固定值）、行高 64→50dp、分组/标题间距收紧、浅色玻璃卡透明度 0.60→0.42 + 主色 22% 描边。1.7.4：5D 桌面小部件（Glance）—— 显示收藏/最近 5 台主机（名称 + user@host:port + 绿点），点主机直达其终端（复用 AppShortcuts.EXTRA_HOST_ID → PendingNav.openTerminalId）；设置页「关于」→「添加主屏幕小部件」一键 requestPinAppWidget；用 Hilt EntryPoint 读 ConnectionDao.topHostsForWidget；MainActivity.onStart 里 updateAll 刷新。1.7.3：终端复制增强 —— 长按选区/双击选词/三击整行、选区工具栏+搜索选中、选区暂停自动滚动+选区模式条、一键复制当前屏/全部 scrollback/上一条命令输出、复制清理（行尾空白/折行拼接/ANSI 剥离，智能拼接可关）、可点元素识别（URL/IPv4/IPv6/路径/git hash）+点按菜单、本地剪贴板历史 20 条+多行粘贴确认；1.7.2：Trime 空白修复——忽略超过窗口 80% 的异常 IME inset + IME 打开时 KeyboardBar 不再叠 navigationBarsPadding；1.7.1 的终端 contentPadding 10dp / 键盘栏改动仍在）。1.7.4 已打 GitHub release（Latest）。
- 旧版本：1.7.0 / code 29 已发布（Latest 仍是 v1.7.0）（`app/build.gradle.kts`）。
- GitHub release：**`v1.7.4` 已发布（Latest）**（5 个 ABI APK + notes `/opt/data/workspace/release_notes_v1.7.4.md`，累计 1.7.2–1.7.4）；v1.7.1、v1.7.0 也在。1.7.2/1.7.3 未单独发 release（并入 1.7.4 notes）。
- 测试基线：**181 tests / 0 failed**（1.8.0 仅文档/版本号，无新单测）（`./gradlew testDebugUnitTest`；解析 `app/build/test-results/testDebugUnitTest/*.xml`）。
- 阶段：5A、5B、5C 完成；5D 7 项全完成（OSC52、鼠标模式、会话日志、大屏分屏、动态快捷方式、命令面板、**桌面小部件 Glance（1.7.4）**）。

## 构建/测试环境
- `source $HOME/tools/env.sh`（jdk21、android-sdk）。
- Debug：`./gradlew assembleDebug` → `app/build/outputs/apk/debug/app-x86_64-debug.apk`。
- Release：
  ```
  export YUY_KEYSTORE=/opt/data/workspace/keys/yuy-ssh-release.jks YUY_KEY_ALIAS=yuy-ssh
  export YUY_KS_PASS="$(cat /opt/data/workspace/keys/yuy-ssh-release.pass)"; export YUY_KEY_PASS="$YUY_KS_PASS"
  ./gradlew assembleRelease   # R8+shrink，~4.5 分钟
  ```
- 模拟器：Redroid Android 13 x86_64，`adb -s redroid-tunnel:5555`，adb 在 `/opt/data/tools/platform-tools/adb`，uiautomator2 在 `/opt/data/tools/redroid-venv/bin/python`（`u2.connect("redroid-tunnel:5555")`）。
- 测试 SSH 服务：`/opt/data/workspace/yuy_test_sshd.py`（`./sshd-venv/bin/python` 启动，`127.0.0.1:2222`，用户 `demo` 密码认证，需 `adb reverse tcp:2222 tcp:2222`；命令 `z` 输出中英混排两行，其余回显 `ran: <cmd>`）。
- 主机指纹（仅测试）：`ssh-rsa SHA256:NdXvzlELzmPRDEi8csWFzragFZp07nvoPpFphmOjDvw`。
- 注意：release 包与 debug 包签名不同 → `adb uninstall com.yuy.ssh` 后装 release 会清数据。当前模拟器装的是 **release x86_64 1.7.4**（数据：主机 release-smoke，demo@127.0.0.1:2222）。

## 关键实现位置（5A–5D）
- 玻璃：`ui/glass/Glass.kt`（LocalGlassEnabled/Dim/DarkScheme/HazeState/WallpaperUri、GlassBackground/GlassCard/GlassBar/GlassChip/GradientBadge/GlassDivider/GradientPrimaryButton）；Haze 依赖 `dev.chrisbanes.haze:haze:1.5.3`（Apache-2.0，licenses.md 已记）。
- 主题：`ui/theme/AppThemes.kt`（6 套）、`TerminalTheme.kt`（15 套 + source + contrast）、`TerminalFonts.kt`（3 款 OFL 字体 + 导入）、`Theme.kt`（YuySshTheme：含状态栏图标明暗）。
- 外观页：`ui/appearance/AppearanceScreen.kt`（预览卡、壁纸 SAF、动态取色、关闭玻璃/降低透明度、跟随应用主题）。
- 终端：`ui/terminal/TerminalScreen.kt`（玻璃顶栏/标签/键盘栏、终端圆角面板、透明度滑杆、行高/字距、光标、鼠标模式、日志录制、大屏分屏）；`TerminalThemePicker.kt`（预览卡选择器）。
- termlib-fork：`TerminalEmulator.setCursorOverride`、`var boldAsBright`（setter 调 native+重绘）、`lineHeightScale`/`letterSpacingEm`。
- 设置：`ui/screens/SettingsScreen.kt`（`SettingsGroup` 玻璃分组 + 行分隔线 + 值/箭头）。
- 5D：`shortcut/AppShortcuts.kt`（动态快捷方式）、`ui/PendingNav.kt`（`openTerminalId`）、`session/SessionManager.kt`（OSC52 `writeClipboard`、日志 `startLogging/stopLogging/stripAnsi`、鼠标 `sendSpecial` 序列）。

## 进行中（1.7.1 真机热修）
- 1.7.1 设备复验：**Redroid 已通过**（`docs/screenshots/hotfix-1.7.1-terminal.png`：首行/提示符/行尾完整、键盘栏在导航条之上）。物理真机（420dpi+）待用户复验。
- 终端裁切回归：`TerminalClipRegressionTest`（4 例）已加；注意真实 Terminal 需 JNI `jni_cb_term`，JVM 单测只能测布局契约。

## 1.7.2 Trime 空白修复（Redroid 已复验，详见 `docs/HOTFIX-ime.md` 末节）
- 根因：Trime 未 setup 时上报 `WindowInsets.ime` = 1232px（整个窗口）→ `imeExtra` 被 clamp 到 328dp 仍把终端挤成 1 行（空白）；另有 IME 打开时 KeyboardBar 还叠 `navigationBarsPadding()`（多扣 48dp，Trime 下只剩 2 行）。
- 修：`terminalImeExtraPadding(..., windowHeightPx)` 对 >窗口 80% 的 inset 返回 0（含百度 60.5% 的合法高键盘）；`imeExtra>0` 时 KeyboardBar 不加导航栏 padding。
- 复验：Trime 未 setup→22 行不空白；Trime 已 setup→5 行（原 2 行）；LatinIME→10 行（原 7 行）；两者都做了 `ls`→`ran: ls` 的终端输入截图（`docs/screenshots/hotfix-1.7.2-*`）。单测 155/0。
- 模拟器现装 **debug 1.7.2（x86_64）**，host `release-smoke`（demo@127.0.0.1:2222），默认输入法切换用 `ime set`。
- 多输入法矩阵 + 六类连接实测：见 `docs/DEVICE-ACCEPTANCE.md` 第 7 节（只写实际做过的）。要点：
  LatinIME/Gboard/Trime 终端输入 `ls`→`ran: ls` 通过；M1（Debian 13 真实 OpenSSH 9.2，非 root 公钥认证）通过、
  M5 一级 ProxyJump 通过（跳板=OpenSSH 22022）、M6 SOCKS5 通过（本地 socks5 11080）；M2 Alpine / M4 IPv6-only 未测；
  M3 只验非标端口 22022；HTTP 代理、讯飞未测。
  追加输入法（用户给的两个 APK）：百度输入法纯净版 ✓（ls→ran: ls，ime 775px/60.5% → 阈值改 80% 后 3 行+KeyboardBar 可见）；
  搜狗输入法（小米版）键盘/布局 ✓（8 行）但 **终端输入未验证**（9 键在 TYPE_NULL 无候选，开组合输入后键盘不再弹）。测试 sshd 仍在 `127.0.0.1:2222`（`sshd-venv`），
  real-OpenSSH 在 22022、socks5 在 11080（adb reverse 已配）——重启模拟器后需重配。

## 1.8.0 收尾（全部完成，遗留见下）
- Trime 空白三步复查：系统设置 ✓ → hosts 页 ✓ → Terminal ✓（§12）。
- 多输入法矩阵：见 §13 表（含「未测」格）。
- 六类连接：见 §14 表。
- 遗留（仍未做）：Alpine、IPv6-only、HTTP 代理流量确认、搜狗输入法、真机（物理机）验收、捏合/顶边上滑。

## 阶段六（6A、6B、6C、6D 完成；mosh 未做；1.12.1 / code 43）
- 6A 已做：认证中心四类（身份/密钥/证书/密码）+ 主机选身份 + 连接按身份解析（DB v7，MIGRATION_6_7，测试 184/0，截图 1.9.0-6a-*）。
- 6A 第二批（1.9.1）：备份含认证数据（v4）+ 主机页证书到期徽标 + 连接测试用身份 + 私钥导出 PIN/警告 + 分享公钥。
- **6A 三个遗留（1.10.0 已补）**：
  - 证书真正上送 JSch：mwiede/jsch 2.28.9 自带 OpenSSH 证书支持（`OpenSshCertificateAwareIdentityFile`）；`SshAuth.PrivateKey.cert` 传证书行，
    `JschEngine` 调 `addIdentity(name, pem, cert, pass)`，`SessionManager`/`ConnectionConfigFactory` 的 CERT 身份同时取配对私钥+证书。
    实测：真实 OpenSSH（AuthorizedKeysFile none + TrustedUserCAKeys）下，JSch 带证书登录成功、裸私钥被拒（`CertAuthRealSshdTest`）；
    Redroid App 内导入 CERT 身份 + 主机 cert-real → 终端 whoami=hermes（`1.10.0-6b-cert-auth-terminal.png`）。
  - BiometricPrompt 门（`ui/lock/SensitiveGateDialog.kt`）：查看密码/导出私钥统一走「指纹 →（失败可）PIN → 都没有则拒绝」；未启用应用锁不再放行。
    Redroid 无指纹硬件：验证了「无 PIN 无指纹 → 拒绝，只给取消」（两张 gate 截图）；指纹弹窗本身未在真机验证。
  - 公钥二维码导出：认证中心→密钥→QR 图标（`PubkeyQrDialog`，仅公钥；`1.10.0-6b-pubkey-qr.png`）。
- **6B WebDAV 同步（1.10.0）**：
  - `sync/SyncModel.kt`：`SyncPayload`（data + tombstones + syncVersion + deviceId）、规范 JSON（Android JSONObject 无 equals → 用 key 排序串比较）、
    三路合并（base=上次同步快照；一边改→用改的；两边改/一删一改→冲突）、墓碑（本地删除由 base 差集推导；保留 90 天；同名重建丢弃墓碑）、
    设置字段级合并（同字段两边改以本地为准）。
  - `sync/SyncManager.kt`：WebDAV GET/PUT + Basic（URL 以 / 结尾自动补 `yuy-ssh-sync.enc`）、`PassphraseCrypto` 端到端加密、
    冲突三选一（本地覆盖 / 远程覆盖 / 保留两份→加密副本可恢复）、离线静默（OFFLINE+pending）、状态 StateFlow 持久化、base 快照与冲突副本均加密存私有目录。
  - `sync/SyncScheduler.kt`：启动 / 回前台 / DB 失效+设置流变化防抖 4.5s / 网络恢复回调触发；应用导入合并结果后静默 4s 防自触发。
  - `BackupManager.applySyncSnapshot`：清空同步范围表 → 全量重建（单事务）→ 删孤立密文；`SyncStorage` 由 `AppModule` 提供（测试可注入独立 prefs/目录）。
  - UI：`ui/sync/SyncScreen.kt`（状态卡、配置、自动同步开关、冲突对话框、冲突副本列表+恢复）；主机页顶部同步状态条（点击进同步页）；
    设置→数据→「同步（WebDAV）」；Manifest `usesCleartextTraffic=true`（载荷本身加密，便于自建 http WebDAV）。
  - 测试：**204 / 0 failed**（+18：`SyncMergeTest` 12、`SyncManagerTest` 6（两套独立 Room/prefs/文件的「设备 A/B」打真实 HTTP 最小 WebDAV）；+2 `CertAuthRealSshdTest`（真实 sshd 夹具缺省则 Assume 跳过））。
  - 真机验收（Redroid 13 + 真实 wsgidav 18081，详见 DEVICE-ACCEPTANCE §18）：首次上传/自动同步/拉取/冲突三选一/保留两份+恢复/
    删除带墓碑不复活/离线待补同步并自动补上；服务器文件仅密文（原始字节无明文，同步密码可解、错口令解不开）。
  - 设备 B 限制（如实）：本机无 KVM、无第二模拟器，Redroid 不能新建用户 → 设备 B 用 Robolectric 双实例真实 HTTP 测试 + 脚本模拟（同一加密格式 PUT 到 wsgidav）。
- **6C（1.11.0）**：
  - SSH Agent 转发：`connections.agentForwarding`（DB v8，MIGRATION_7_8，迁移测试）；编辑页高级 Tab 开关；`SshConnectConfig.agentForwarding`；
    `JschEngine` 用 `jsch.configRepository = OpenSSHConfig.parse("Host *\n ForwardAgent yes")`（注意：`session.setConfig("ForwardAgent")` 不生效，
    JSch 在 `Session.applyConfigChannel` 里读的是 JSch 级 ConfigRepository），`ChannelAgentForwarding` 用本会话 identityRepository 的密钥签名。
    实测：`AgentForwardRealSshdTest`（真实 OpenSSH 22025，AuthorizedKeysFile 纯公钥）：远端嵌套 `ssh -p 22025` 经转发 agent 成功（`AGENT_NESTED_OK`），
    不开转发 → `Permission denied (publickey)`。备份/同步含 `agentForwarding` 字段。
  - ssh_config 导入增强：`SshConfigParser`（Host * 默认值继承、IdentityFile、ProxyJump、Match 忽略、重复 Host 只取第一个）、
    `SshConfigImport.plan`（纯函数：同名连接→更新、IdentityFile 文件名匹配密钥、ProxyJump 按连接名/host 解析）、
    `ConnectionRepository.setJumpChain`、`SettingsViewModel.importSshConfig` 汇总计数+警告。`SshConfigParserTest` 8 例。
    踩坑：`session.setConfig("ForwardAgent","yes")` 不生效（JSch 读 JSch 级 ConfigRepository），必须 `jsch.configRepository = OpenSSHConfig.parse(...)`；
    另 `BackupManager.buildBackupData()` 首版漏传 agentForwarding 导致同步「无变化」，已修并加 `AgentForwardingBackupTest`。
  - Redroid 实测（§19）：agent-real 开关 ON → 终端嵌套 ssh 输出 AGENT_DEVICE_OK；ssh_config 导入 2 台（Host * 默认 User=ops、ProxyJump cfg-bastion、IdentityFile→cert-key）提示「已导入 2 台（新建 2 / 已存在 0），绑定密钥 1，绑定跳板 1」；同步密文解出 jumps/identityName/agentForwarding。
  - release 1.11.0 已打包验证（5 ABI apksigner 通过；Redroid 1.10.0→1.11.0 覆盖安装成功）。
  - **mosh：未实现**（结论：mosh-client 是 C++ 原生程序，需 NDK 交叉编译 protobuf/openssl/ncurses/utempter + pty 桥；本机无 NDK，成本超本轮，已写入 README 限制）。
- 6D SFTP 双栏/在线编辑/小部件片段/性能对比：未开始。
- 测试基线：**214 tests / 0 failed**（新增 10：AgentForwardRealSshdTest 2、Migration7To8Test 1、SshConfigParserTest +6、AgentForwardingBackupTest 1）。
- 测试基线：**204 tests / 0 failed**（`./gradlew testDebugUnitTest`）。
- 1.10.0 release 已打包并验证：5 ABI APK `apksigner verify` 通过（证书 SHA-256 同前）；Redroid 1.9.1→1.10.0 `install -r` 成功、数据保留。

## 下一步（按顺序）
1. ~~桌面小部件（Glance）~~ — 1.7.4 已做（`e98c95a`），Redroid 实测见 DEVICE-ACCEPTANCE §9。
2. ~~release 包完整冒烟~~ — 1.7.4 已做（DEVICE-ACCEPTANCE §10）：空态/新建主机/TOFU/终端 ls/SFTP 列表/备份导出+导入 均通过；Glance provider 在 R8 后保留。
3. ~~GitHub release~~ — **v1.7.4 已发布（Latest）**，5 ABI APK + notes。
4. **真机验收矩阵**（**只剩需物理真机/用户**，无真机则维持「未验证」）：多款中文输入法、二维码摄像头扫码、Alpine/IPv6-only/HTTP 代理、大屏分屏、动态快捷方式、release 下小部件 pin。
5. 已知限制清理：已更新 README / PHASE5D 的过时表述（多输入法已测情况、5D 完成）。


## 签名与 keystore（长期保管 —— 丢了就无法覆盖升级）

- **keystore**：`/opt/data/workspace/yuy-ssh-signing/yuy-ssh-release.jks`
  （PKCS12，alias `yuy-ssh`，RSA 4096，valid 到 2054-05-10）
  证书 SHA-256：`DC:F5:3B:0B:1F:56:31:4F:8C:5E:14:DC:94:A4:3D:34:C4:C0:6F:8A:8E:7D:A1:79:D0:0B:E6:5C:34:61:33:69`
- **密码**：`/opt/data/workspace/yuy-ssh-signing/keystore.properties`（chmod 600，repo 根也有同名副本，`.gitignore` 已忽略：
  `keystore.properties` / `*.jks` / `*.keystore` / `*.p12`）
  内容：`storeFile=…yuy-ssh-release.jks` / `storePassword=…` / `keyAlias=yuy-ssh` / `keyPassword=…`
- **打包**：`app/build.gradle.kts` 优先读环境变量（`YUY_KEYSTORE` / `YUY_KS_PASS` / `YUY_KEY_PASS` / `YUY_KEY_ALIAS`），
  否则读 repo 根 `keystore.properties`；两者都没配 → release 包会没有 signingConfig（**不要再发未签名包**，见 DEVICE-ACCEPTANCE §15）。
- **CI**：GitHub Secrets `KEYSTORE_BASE64`（jks 的 base64）、`YUY_KS_PASS`、`YUY_KEY_PASS`；
  workflow 里 decode 到 `$RUNNER_TEMP` 后 `assembleRelease` 并逐包 `apksigner verify`。
- **备份要求（重要）**：把 `yuy-ssh-release.jks` 和 `keystore.properties` 复制到**至少两个离机位置**
  （密码管理器 / 加密 U 盘 / 离线备份）；**绝不进 git**。
  这把钥匙丢了 → 已装的 App 无法被新版覆盖，只能卸载重装（丢数据）。
- 版本：**1.11.0 / versionCode 41**（6C：SSH Agent 转发 + ssh_config 导入增强；mosh 未做。1.10.0 / 40 = 6B WebDAV 同步 + 6A 三个遗留；1.9.1/39 = 6A 第二批）（1.8.2：阴影令牌 —— 浅色阴影 alpha ≈1/3、elevation 8→2.5dp、ambient≈0 只留向下 spot；深色不变；玻璃关=最轻 1dp；终端框/卡片/顶栏底栏/FAB 统一走 `Glass.shadowFor`。1.8.1：（签名修复；1.8.0 的 5 个 APK 未签名无法安装，已作废）。

## 1.8.1 紧急修复：release 包签名
- 1.8.0 发出去的 5 个 APK 没有签名（无 v1/v2/v3 块）→ 真机装报「解析软件包时出现问题 (33) packageInfo is null」。
- 修：`build.gradle.kts` 读 `keystore.properties`/env 的 signingConfig；生成 release keystore（RSA 4096 / alias yuy-ssh）；
  CI 用 Secrets 注入并 `apksigner verify`；5 个 ABI 包全部 `apksigner verify` 通过（V2 Signer 证书 SHA-256 同上）。
- 升级路径实测：Redroid 装签名 1.8.0（versionCode 35）→ 建主机 `upgrade-test` → `adb install -r` 1.8.1（36）成功 →
  主机仍在（共 1 台），versionName 1.8.1。截图 `1.8.1-signed-upgrade.png`。
- v1.8.0 Release 资产已删除、Release 标注作废；新发 **v1.8.1**（5 个已签名 APK）。

## 约定与规范（用户要求）
- 中文回复；每段独立提交、附测试数/截图/已知限制；**不许用单测冒充真机可用**；文档不得与实现不一致。
- 凭据只以 AndroidKeystore AES-256-GCM 密文落库；诊断包必须脱敏。
- 新库必须核查许可证并记入 `docs/licenses.md`。
- 自主连续执行：不要停下来等「继续」，做完一项验一项提交一项再继续；只有 ①缺凭据 ②不可逆操作 ③同一问题失败 3 次才停下来问（见 `/opt/data/SOUL.md`）。

### 6D（1.12.0 / code 42）
- SFTP 双栏：`SftpViewModel` 加 `SftpPane`/`dual`/`busy`/`toggleDual/loadSecond/second*/transferSelected`；`SftpScreen.kt` 加 `SftpDualContent`/`DualPane`/`shortPath`，单栏菜单「双栏模式（左右互传）」。
  复制/移动 = download→upload（stat 字节校验、同名 `name (1).ext`、目录跳过），完成后两栏刷新。Redroid 实测：zdual-src → zdual-dst 复制 fs1.txt、移动 fs2.txt，宿主机 ls 一致（截图 `1.12.0-6d-dual-copy.png`、`-dual-move.png`）。
- 小部件片段：`HostsWidget.kt` 加片段区（`pickWidgetSnippets`，收藏优先/前 3）+ `WidgetCopyActivity`（透明 Activity 写剪贴板 + Toast）+ `SnippetDao.getAll()` + `SnippetsViewModel` 变更后 `HostsWidgetUpdater.refresh`；
  `WidgetSnippetTest` 2 例。Redroid 桌面放置未成功（requestPinAppWidget 未弹框/拖拽被并发干扰）—— 桌面真实呈现**未验证**，README 已注明。
- 性能：`PerfBenchmarkTest`（`PERF|` 行）+ `docs/PHASE6D-perf.md`：PBKDF2 64KB 119/118ms、合并 300 主机 7ms、BackupCodec 1/2ms、SFTP 排序 5000 项 2ms、真实 sshd `/usr/bin` 42ms、1MB 上/下 4ms。
- 测试：220 / 0（见 §20.5；ForwardIntegrationTest 全量下偶发超时，单跑 --rerun-tasks 2/2 通过，soTimeout 5s→15s）。
- release 1.12.0 五 ABI 签名校验 + Redroid 1.11.0→1.12.0 覆盖安装通过。

### 6D 补完（1.12.1 / code 43）
- 本地栏（SAF）：`LocalBrowser`（DocumentsContract 树/文档 URI：list/displayName/createDocument/delete）；`SftpViewModel` LocalPane + localMode + local*/transferLocalToRemote/transferRemoteToLocal；
  `SftpTransferManager` 增加 onFinished 回调（移动成功后删源）；`SftpFormat.uniqueName` 共用命名规则；UI `LocalDualPane` + 右栏「本机/远端」切换 + TransferBar 复用。
  Redroid：SAF 选 /sdcard/Download/ylocal；l1 复制→远端、l2 移动→远端（本机删除）、r1 复制到本机、r2 移动到本机（远端删除）、再次复制 l1 得 `l1 (1).txt`；截图 `1.12.1-local-*`、`-remote-*`。
- 高亮：`CodeHighlight`（shell/yaml/json/conf 词法）+ `HighlightTransformation` + EditorDialog 开关/大文件 >500KB 自动关；单测 10；Redroid app.yaml 截图 `1.12.1-yaml-highlight.png`。
- 小部件：`WidgetRunActivity`（选主机 → JschEngine.exec → `SnippetResultNotifier` 通知；请求 POST_NOTIFICATIONS）、片段行「复制/执行」、`widgetRowCounts` 限行；
  修正 §20.3 结论：pin 确认框其实能弹，之前是被自动化 dump 把 MainActivity 拉回前台顶掉；修 Glance 两个坑（Column ≤10 子元素、Responsive 退档 → Exact）；Redroid 桌面 3x2 显示片段，执行 uptime 通知、复制 Toast 均实测。
- 测试 238 / 0；release 5 ABI 签名校验 + 1.12.0→1.12.1 覆盖安装；GitHub Release v1.12.1（5 APK + notes）。

### 1.13.0（code 44）
- 延迟探测：`HostProbe.probeSshBanner`（TCP+SSH banner 3 次中位数，<1ms 拒绝并记原因；读不到 banner 判失败）、`HostProbeRunner`（直连 banner / 跳板·代理 JSch 握手，logcat `HostProbe`）、`ProbeDisplay`（「—」/方式·时间/10 分钟过期）；HostDetail 共用。单测 HostProbeTest 7、ProbeDisplayTest 3。
  Redroid：agent-real 27ms；gh-ssh github.com:22 166ms（电脑侧 134.5ms，同量级）。
- 拖拽排序：DB v9 sortOrder（MIGRATION_8_9）、BackupConnection.sortOrder + BackupGroup、SyncKinds.GROUP、SyncMerge order-only 取远程；HostSort.MANUAL + beginDrag/dragHost/dragGroup/endDrag + `ManualOrder` 纯函数 + UI 长按拖拽（64dp、触觉、animateItem）。修了未分组 null-key 拖拽无效的 bug（回归测试）。
  Redroid：拖 cert-real 下移 → DB cert-real 0/agent-real 1；同步后 payload sortOrder 一致（syncVersion 22）。
- 检查更新：`update/UpdateChecker`（API/解析/仅升不降/ABI/摘要/下载大小校验）+ SettingsViewModel/Screen 面板 + MainActivity 静默检查 + REQUEST_INSTALL_PACKAGES + FileProvider updates；-PfakeVersionCode/Name 测试包。Redroid：1.13.0 显示已最新；1.11.0(40) 检出 1.12.1 → 下载 10470441 字节 → 安装器 → 装成 1.12.1(43) → 回装 1.13.0(44)。
- 长按菜单/文本选择：fork Terminal `onLongPressMenu`；菜单 7 项；SessionTextDialog（TextView 可选 + 全选/复制所选）；保存/分享副本、清除（VM clearTerminal）。Redroid 截图 longpress-menu/select-page/select-all。
- 键盘栏：`TerminalKeys` + KeyboardBar 重写（两行 44dp 大键、附加键行、单行模式）、toggleIme、设置自定义对话框、AppSettings 默认两行 + resetKeyboardDefaults。单测 TerminalKeysTest 4、KeyboardSettingsTest 1。Redroid 截图 kb-two-rows/kb-custom-dialog/ctrlc/ctrl-armed。
- 测试 269（本轮全量跑 1 例 `ForwardIntegrationTest.dynamic_socks5_forward_relays_through_ssh` 偶发 `Read timed out`，单跑 `--rerun-tasks` 2/0 通过；其余 268 通过）。release 5 ABI 签名校验 + 覆盖安装验证（1.13.0 / code 44，冷启动 TotalTime 1850ms）。

### 1.13.1（code 45）真机反馈三件
- 折行拼接严格化：`joinWrappedLines(lines, cols, wraps?)` trim 后按「末列非空」判定；`wraps` 全 false（JNI 未填 `softWrapped`）回落启发式；`TerminalSearchBridge.lineWraps()` + Terminal 快照 + TerminalScreen 四类复制路径传 flags。CopyToolsTest +7（共 32）。
- 键盘栏：默认双行不变；单行按钮 `widthIn(min=40.dp)`；KeyboardSettingsTest +1（老用户 false 保留）。Redroid `pm clear` 全新状态 → 设置默认 + 终端两行；单行切换后按键盒 44dp。
- 长按选区：Terminal 移除 `onLongPressMenu`，长按回 Selection（放大镜/边缘自动滚动/手柄）；`SelectionController.selectedText()`；`SelectionToolbarModel`（复制/全选/分享/菜单 + 5 个菜单项）；TerminalScreen 选区工具栏替换旧 banner，删长按对话框。LongPressSelectionRegressionTest 5 例。
- 测试 282 / 0（含 1.13.0 偶发用例全量通过）。5 个 release APK 签名校验通过，Redroid 1.13.0→1.13.1 覆盖安装。
- 备注：为做全新安装验证执行 pm clear，AndroidKeyStore 密钥被清 → 旧数据备份的密文无法解密（AEADBadTagException），已记录，非本轮改动。

### 1.13.2（code 46）
- 恢复选择文本页入口：TerminalScreen ⋮ 菜单加「复制整个会话（选择文本）」（紧跟「复制全部会话」）；选区工具栏菜单加「复制整个会话（选择文本）」「复制全部会话」（menuActions 6 项）；termlib Terminal 溢出菜单同步 + `onSessionTextRequested` 回调；文案去掉 scrollback（复制全部会话 / 已复制全部会话）。
- 回归单测 +2（LongPressSelectionRegressionTest 7）：入口存在/顺序/点击打开选择页、无 scrollback 文案、菜单模型与 termlib 菜单一致、选择页仍带 lineWraps。
- 测试 284 / 0；夹具证书过期已重签（-V +365d）。5 APK 签名校验通过，Redroid 1.13.1→1.13.2 覆盖安装并截图（⋮ 菜单 / 选择页 / 选区菜单）。
