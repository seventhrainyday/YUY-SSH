# 阶段五 5D — 日常体验功能（进行中）

| 功能 | 状态 | 说明 |
|---|---|---|
| OSC 52 剪贴板写入 | ✅ 完成 | 默认关；设置→安全可开，附风险提示；`SessionManager` 接 termlib `onClipboardCopy` |
| 鼠标模式开关 | ✅ 完成 | 终端菜单「鼠标模式」；触摸 → SGR `ESC[<0;col;rowM/m`，基于 `emulator.dimensions` 换算单元格 |
| 会话日志录制导出 | ✅ 完成 | 每会话 `logBuffer`，`stripAnsi()` 去 CSI/OSC，顶栏「● 录制中」指示，停止后 SAF `CreateDocument` 导出 `.log` |
| 全局命令面板 | ✅ 完成 | 主机页搜索框输入时显示匹配的**工具动作**（新建连接/命令片段/端口转发/密钥库/已知主机/代理/二维码导入/扫码导入/外观），点击直达；主机已随搜索过滤；**片段标题搜索尚未接入**；无键盘快捷键/无障碍面板入口 |
| 桌面快捷方式 | 🟡 部分 | `AppShortcuts.sync` 把最近使用的 4 台主机注册为动态快捷方式（`ShortcutManagerCompat`，启动单例 MainActivity 直达终端）；未在真机桌面实测 |
| 桌面小部件（Glance） | ✅ 完成（1.7.4） | `widget/HostsWidget.kt`：`HostsGlanceWidget` 显示 收藏→最近 5 台主机（名称 + user@host:port + 绿点）；点主机 → `AppShortcuts.EXTRA_HOST_ID` → `PendingNav.openTerminalId` 直达终端；设置→关于→「添加主屏幕小部件」走 `requestPinAppWidget`；`MainActivity.onStart` 调 `HostsWidgetUpdater.refresh`。Redroid 实测：桌面渲染 2 台主机（`1.7.4-widget-home.png`）、点 release-smoke 直达终端已连接（`1.7.4-widget-open-terminal.png`）；未在真机桌面实测 |
| 横屏 / 大屏分屏 | ✅ 完成 | `screenWidthDp ≥ 720` 且 ≥2 会话时 Row 并排两个 Terminal（键盘只给活动会话，点击右窗切为活动）；**仅编译与单测通过，未在真机/横屏模拟器上实测** |

## 已知限制（如实）
- 5D 七项均已完成（含 1.7.4 Glance 小部件）；未在**物理真机**桌面/大屏上实测（仅 Redroid）。
- 真机验收矩阵（多输入法、二维码摄像头扫码、Alpine/IPv6-only/HTTP 代理 等）仍**未验证**；
  Redroid 上已验：LatinIME/Gboard/Trime/百度输入法（搜狗键盘通过、输入未验证）、M1 OpenSSH / M5 ProxyJump / M6 SOCKS5（见 DEVICE-ACCEPTANCE §7）。

## 1.7.0 release 构建与冒烟（Redroid Android 13 x86_64，模拟器非真机）
- `assembleRelease`（R8 + shrinkResources）成功，ABI 分包：arm64 9.81 MB / armeabi-v7a 8.96 MB / x86 8.91 MB / x86_64 9.55 MB / universal 18.76 MB（R8 前 arm64 21.4 MB）。
- 卸载 debug 后安装 `app-x86_64-release.apk` 启动成功，主机页空态正常渲染（未见 R8 反射导致的崩溃）；**连接/终端/SFTP/备份导入的 release 全流程冒烟与真机未做**。
- （1.7.4 已补：release x86_64 冒烟通过 —— 新建主机/TOFU/终端 `ls`/SFTP 列表/备份导出+导入，详见 `docs/DEVICE-ACCEPTANCE.md` §10。）
