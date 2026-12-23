# 阶段五 5B — 液态玻璃主题系统（初版，v1.6.2）

## 材质令牌与组件（`ui/glass/Glass.kt`）
- CompositionLocal：`LocalGlassEnabled / LocalGlassDim / LocalDarkScheme / LocalAppTheme / LocalHazeState / LocalWallpaperUri`
- `Glass.surfaceTint(dark, dim)`：深色白叠 0.10（dim 0.20）/ 浅色 0.60（dim 0.84）；`Glass.corner = 26dp`
- `GlassBackground`：主题渐变壁纸 + 2 个柔光光斑 + 可选自定义图片（SAF 选图，深色压暗 0.50 / 浅色提亮 0.42）
- `GlassCard`（半透明 + 1dp 渐变描边 + 顶部高光 + 8dp 阴影）、`GlassBar`（**Haze 1.5.3 真实背景模糊**，API 32+；低版本走 Haze fallback / 无 Haze 时半透明纯色）、`GlassChip`、`GlassDivider`、`GradientBadge`、`GradientPrimaryButton`
- 新库 `dev.chrisbanes.haze:haze:1.5.3`（Apache-2.0，待补 licenses.md）

## 主题（`ui/theme/AppThemes.kt`，6 套）
墨夜青（默认）· 26清新 · 液态夜（深色）· 樱花（浅/深）· 深海（深色）· 纯净（无壁纸/无玻璃，深色=AMOLED 纯黑）
每套含：light/dark 完整 colorScheme（无 M3 默认紫）、深/浅壁纸渐变、配对终端主题（浅/深）
`AppSettings`：appThemeId / dynamicColor / glassEnabled / glassDim / wallpaperUri / terminalFollowApp；
`applyTerminalFollowIfNeeded()` 在主题/模式切换时同步终端主题；手动选终端配色自动关闭跟随

## 外观页（`ui/appearance/AppearanceScreen.kt`）
- 主题模式（跟随系统/浅色/深色，与配色分开）
- 6 张**主题预览卡**网格（迷你顶栏 + 主机卡 + 连接/编辑按钮 + 底部胶囊，按该主题真实配色/壁纸/当前深浅渲染），选中高亮 + 已选
- 玻璃效果：关闭玻璃（纯色兜底）/ 降低透明度 / 选择壁纸图片… / 清除壁纸
- 动态取色（Android 12+ 才显示）
- 终端：跟随应用主题开关 + 配对表文字
- 入口：设置 → 「外观（玻璃主题 / 壁纸 / 动态取色）」

## 布局
- 底部导航改为**悬浮胶囊玻璃栏**（`FloatingCapsuleBar`，`GlassBar` + 选中胶囊指示器 + 弹簧缩放/颜色动画）
- 全局：`YuySshApp` 根布局 = `GlassBackground` + 透明 Scaffold + HazeState 提供
- 主机卡片、工具页卡片换 `GlassCard`

## 备份
`BackupSettings`（themeMode / appThemeId / terminalThemeId / font / keyboard / glass / follow / dynamic …）
随加密备份导出，导入时应用（`BackupSettingsTest` 往返）

## 测试
新增 5：`AppThemesTest`(3) `GlassTokensTest`(1) `BackupSettingsTest`(1)；总计 **127 tests / 0 failed**
真机截图（Redroid）：`glass-ink-hosts.png`、`glass-fresh26-hosts.png`、`glass-liquid-hosts.png`、`glass-appearance-fresh26.png`、`glass-appearance-liquid.png`

## 本子阶段尚未做（后续 5B/5C 继续）
- 主机头像 / 工具页图标的 squircle 渐变底（`GradientBadge` 已备但未接入）
- 按压缩放 + 高光扫过动画、壁纸光斑视差
- 终端页玻璃化（半透明背景滑杆、玻璃键盘栏）、弹窗/菜单/抽屉玻璃
- 动态取色 + 自定义强调色板（目前仅 Material You 开关）
- API 26–30 降级截图、中端机滚动帧率实测
- 每套主题的「主机列表 / 工具页 / 设置外观页 / 终端页」四联截图（目前只截了主机列表 + 外观页，3 套主题）
