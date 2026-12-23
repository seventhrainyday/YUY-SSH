# YUY-SSH PROGRESS（新会话先读这个）

## 当前状态（2026-12-23）
- 仓库：`/opt/data/workspace/pocketssh`，remote `github.com/seventhrainyday/YUY-SSH`，分支 `main`，最新提交见 `git log -1`（文档提交后）。
- 版本：**1.7.1 / versionCode 30**（1.7.1 真机热修：终端 `contentPadding=10dp` 置于测量区内部，修复圆角裁切首尾字符；键盘栏 `navigationBarsPadding`；单行键盘排除 PgUp/PgDn/Home/End）。1.7.1 **未打 GitHub release**（等真机复验后打）。
- 旧版本：1.7.0 / code 29 已发布（Latest 仍是 v1.7.0）（`app/build.gradle.kts`）。
- GitHub release：`v1.7.0` 已发布（Latest），5 个 ABI APK + notes（`/opt/data/workspace/release_notes_v1.7.0.md`）。
- 测试基线：**149 tests / 0 failed**（`./gradlew testDebugUnitTest`；解析 `app/build/test-results/testDebugUnitTest/*.xml`）。
- 阶段：5A、5B、5C 完成；5D 完成 6 项（OSC52、鼠标模式、会话日志、大屏分屏、动态快捷方式、命令面板），**只差桌面小部件（Glance）**。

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
- 注意：release 包与 debug 包签名不同 → `adb uninstall com.yuy.ssh` 后装 release 会清数据。当前模拟器装的是 **release x86_64**（空数据）。

## 关键实现位置（5A–5D）
- 玻璃：`ui/glass/Glass.kt`（LocalGlassEnabled/Dim/DarkScheme/HazeState/WallpaperUri、GlassBackground/GlassCard/GlassBar/GlassChip/GradientBadge/GlassDivider/GradientPrimaryButton）；Haze 依赖 `dev.chrisbanes.haze:haze:1.5.3`（Apache-2.0，licenses.md 已记）。
- 主题：`ui/theme/AppThemes.kt`（6 套）、`TerminalTheme.kt`（15 套 + source + contrast）、`TerminalFonts.kt`（3 款 OFL 字体 + 导入）、`Theme.kt`（YuySshTheme：含状态栏图标明暗）。
- 外观页：`ui/appearance/AppearanceScreen.kt`（预览卡、壁纸 SAF、动态取色、关闭玻璃/降低透明度、跟随应用主题）。
- 终端：`ui/terminal/TerminalScreen.kt`（玻璃顶栏/标签/键盘栏、终端圆角面板、透明度滑杆、行高/字距、光标、鼠标模式、日志录制、大屏分屏）；`TerminalThemePicker.kt`（预览卡选择器）。
- termlib-fork：`TerminalEmulator.setCursorOverride`、`var boldAsBright`（setter 调 native+重绘）、`lineHeightScale`/`letterSpacingEm`。
- 设置：`ui/screens/SettingsScreen.kt`（`SettingsGroup` 玻璃分组 + 行分隔线 + 值/箭头）。
- 5D：`shortcut/AppShortcuts.kt`（动态快捷方式）、`ui/PendingNav.kt`（`openTerminalId`）、`session/SessionManager.kt`（OSC52 `writeClipboard`、日志 `startLogging/stopLogging/stripAnsi`、鼠标 `sendSpecial` 序列）。

## 进行中（1.7.1 真机热修）
- 1.7.1 设备复验**未完成**：模拟器（Redroid）已重建主机 `release-smoke`（127.0.0.1:2222 / demo），但自动化脚本点击主机卡片打开终端未成功（列表停在主机页）；需要手动进终端截图确认 MOTD 首行 W、提示符、行尾 guides/setup-alpine 完整、键盘栏不与手势条重叠。
- 待补：终端裁切截图回归测试（80 列重复字符 + 首尾标记 × 字号/字距/行高组合）。

## 下一步（按顺序）
1. **桌面小部件（Glance）**：`androidx.glance:glance-appwidget`，显示最近/收藏主机（名称+在线状态），点击直达终端（复用 `PendingNav.openTerminalId`）；manifest 注册 appwidget receiver + xml provider 配置；README/docs 同步。
2. **release 包完整冒烟**（模拟器）：当前装的是 release 空数据 → 建主机 `yuy-theme` `127.0.0.1:2222` demo/密码 → 终端连接 → 输 `z` → 截图；再测 SFTP/备份导出导入；确认 R8 无反射问题。
3. **真机验收矩阵**（需用户真机，无真机则维持「未验证」）：多款中文输入法（搜狗/百度/讯飞/Gboard ≥2）、二维码摄像头扫码、Debian/Alpine/NAT 非标端口/IPv6-only/跳板/代理；按 `docs/DEVICE-ACCEPTANCE.md` 执行并回填结果。
4. 已知限制清理：README / `docs/PHASE5D-daily-features.md` 里「未验证」项随验证结果更新；大屏分屏、动态快捷方式需真机实测。

## 约定与规范（用户要求）
- 中文回复；每段独立提交、附测试数/截图/已知限制；**不许用单测冒充真机可用**；文档不得与实现不一致。
- 凭据只以 AndroidKeystore AES-256-GCM 密文落库；诊断包必须脱敏。
- 新库必须核查许可证并记入 `docs/licenses.md`。
- 自主连续执行：不要停下来等「继续」，做完一项验一项提交一项再继续；只有 ①缺凭据 ②不可逆操作 ③同一问题失败 3 次才停下来问（见 `/opt/data/SOUL.md`）。
