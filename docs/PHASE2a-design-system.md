# 阶段二（第 1 部分）— 设计系统 + 四页导航（v1.2.0，进行中）

> 阶段二尚未完成，本文件记录已落地的部分（2a）。剩余：主机列表重做、主机详情、连接编辑分段+测试连接、终端页打磨、全局动效/触感。

## 设计系统（`ui/theme/`）
- `Color.kt`：深/浅两套令牌（背景/表面/描边/强调/文字/错误）+ 语义状态色（StatusOk/Warn/Err）
- `Dimens.kt`：8dp 间距体系（Spacing.xs/sm/md/lg/xl/xxl）、圆角（Radius.sm/md/lg）、`TouchTarget = 48dp`
- `Theme.kt`：`ThemeMode`（SYSTEM / LIGHT / DARK）+ `YuySshTheme(themeMode)`，真·浅色方案
- `TerminalTheme.kt`：**5 套终端配色**（Midnight / Solarized Dark / Dracula / Gruvbox Dark / Light），各 16 ANSI 色

## 设置持久化（`data/settings/AppSettings.kt`）
SharedPreferences + StateFlow：主题模式、终端配色、终端字号（8–24sp）、保持屏幕常亮、键盘栏两行、触感。

## 四页底部导航（`ui/YuySshApp.kt`）
`主机 / 会话 / 工具 / 设置`（NavigationBar，选中态由 NavBackStackEntry 决定；非四页路由时隐藏底栏）
- **主机**：原 ConnectionsScreen
- **会话**：`SessionsScreen` 列出 SessionManager 活跃会话（状态文案），点开进终端、可关闭
- **工具**：`ToolsScreen` — 命令片段、端口转发（先选主机 `PickConnectionScreen` 再进 PortForwardsScreen）；
  密钥库/已知主机/代理占位（阶段三）
- **设置**：分组列表（外观 / 终端 / 安全 / 数据 / 关于）

## 设置页重构（`ui/screens/SettingsScreen.kt`）
列表式分组；新增：主题模式选择、终端配色选择、字号 ±、保持屏幕常亮、键盘栏两行；原有 PIN/指纹/加密备份/ssh_config 导入保留。

## 终端接线
`TerminalViewModel` 注入 AppSettings → TerminalScreen 应用：主题前景/背景色、ANSI 调色板（emulator.setAnsiPalette）、
initialFontSize、keepScreenOn（LocalView）。

## 测试 / 产物
- `./gradlew testDebugUnitTest` → **59 tests, 0 failed**（新增截图：sftp-list-light、tools-dark、tools-light）
- 截图：`docs/screenshots/sftp-list-light.png`、`tools-dark.png`、`tools-light.png`（Robolectric，非真机）
- 版本 1.2.0（versionCode 5）

## 已知遗留（阶段二后续）
- 主机列表/详情、连接编辑分段 + 测试连接（DNS→TCP→握手→指纹→认证）、终端页菜单/标签/横幅、键盘栏两行（开关已存，UI 待接）、系统字体缩放/双栏适配尚未做
- 工具页的密钥库/已知主机/代理为占位（阶段三）
