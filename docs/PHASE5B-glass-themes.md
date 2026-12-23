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

## 首版截图审查修复（P0/P1/P2）
- **P0 深色文字不可读**：根因 = `Scaffold(containerColor = Color.Transparent)` 使 `contentColorFor()` 回落到 `LocalContentColor` 默认黑色；改为显式 `contentColor = colorScheme.onBackground`。另加状态栏/导航栏图标明暗跟随（`WindowCompat` + `isAppearanceLightStatusBars/NavigationBars`），修复深色下状态栏黑字黑底。
- **P0 外观页预览卡**：主题名/副标题改用**预览主题自身**的 `cs.onSurface / onSurfaceVariant / primary`，不跟随当前 App 主题。
- **P0 主机卡右侧重叠**：根因 = SwipeToDismissBox 的 `backgroundContent`（含「连接」文字）常驻绘制，透过半透明玻璃卡渗出；改为仅 `dismissDirection != Settled` 时绘制。长主机名 ellipsize 验证通过。
- **P0 对比度自检**：新增 `AppThemeContrastTest`（每主题 × 浅/深 × 8 个角色，正文 ≥4.5、强调 ≥3.0），修正 ink/plain 浅色 primary `#0E8A70 → #0C7D63`（5.09:1）、深色 primaryContainer `#1E7A63 → #16624F`（6.14:1），全部通过（见测试输出表）。
- **P1 深色玻璃**：`Glass.surfaceTint` 深色 0.10 → 0.075（dim 0.17）；描边高光 0.42 → 0.52；深色壁纸加青绿 `#2FE3B8`、蓝紫 `#6C5CE7` 柔光光斑。
- **P1 图标容器**：`HostStyle.avatarGradient(key)` 稳定双色渐变；主机头像与工具页图标改 `GradientBadge`（squircle + 渐变 + 高光描边 + 白字）；外观页深色预览卡内模拟卡与底栏改半透明玻璃（原为灰实心条）。
- **P2**：底栏选中胶囊用当前主题 `primary`（26清新=蓝）；FAB 改主题渐变（primary→tertiary）+ 白加号 + 玻璃描边；搜索框改玻璃容器 + 浅色下描边 alpha 0.65；浅色 chips 选中态用 `primary`。
- 截图：`glass-26fresh-hosts.png`（含长主机名）、`glass-liquid-hosts.png`、`glass-appearance-light.png`、`glass-appearance-dark.png`。

## 第二轮审查修复（v1.6.6）
1. 外观页：预览框**内**用被预览主题配色，框**外**主题名/副标题/「已选」一律用当前页面主题取色（浅色页不再出现白字）。
2. 主机列表底部 contentPadding 96dp → 196dp（FAB 58 + 悬浮底栏 + 间距），最后一台可完整滚出。
3. 状态点：在线=饱和绿实心点+对比描边，离线=饱和红实心点+描边，未知=空心描边圆环（深浅都醒目）。
4. 底栏选中胶囊 = `primaryContainer` + 图标/文字 `onPrimaryContainer`（26清新=蓝色系，不再淡紫）。
5. 头像渐变色：`HostStyle.avatarKey` 分组取组名、未分组取主机名 → `avatarGradient(key)` 稳定双色，同组同色、单机按名哈希。
6. 排序/筛选 chips 改 `FilterPill`：未选中 = 玻璃底 + 深色下 0.34 / 浅色 0.85 描边 + `onSurface` 文字；选中 = `primaryContainer` + `onPrimaryContainer`。
截图：`r2-hosts-{26fresh,liquid,sakura,deepsea,plain}.png`、`r2-appearance-{light,dark}.png`、`r2-tools-{plain,dark}.png`、`r2-settings-{plain,dark}.png`。

## 第三轮审查修复（v1.6.7）
1. 全局底部 inset：`NavHost` 在悬浮底栏可见时统一额外留 72dp（主机列表 196dp 含 FAB），设置页滚到底「关于/版本」完整可见（`r3-settings-bottom.png`）。
2. 头像渐变：`avatarKey(groupName, host, id)`（分组取组名、未分组取 `host#id`）+ FNV-1a 加雪崩混合，`avatarGradient` 第二色 `(i+3+(i%2))`；`HostStyleAvatarTest` 断言 6 台不同主机 ≥4 种渐变且稳定。
3. 终端页玻璃化：顶栏/标签栏/键盘栏按键改玻璃胶囊（玻璃底+描边+primaryContainer 选中）；根背景透明透出壁纸；`Terminal(backgroundColor = Transparent)`；`AppSettings.terminalBgOpaque/terminalBgAlpha`，`SessionManager.applyTerminalBgOpacity()` 把 alpha 应用到 defaultBackground；终端菜单新增「终端背景不透明：开/关」「背景透明度…」（滑杆 0.35–1.0）。
4. 终端主题选择器弹窗加 `heightIn(max = 400dp)`，修复「确认保存」按钮被挤出屏幕。
5. 截图：`r3-terminal-glass.png`（IME 弹出，输入行+键盘栏完整可见）、`r3-theme-{midnight,dracula,light}.png`（同内容三主题）、`r3-settings-bottom.png`。

## 仍未完成
- 设置页按分组玻璃卡片化（当前为玻璃底行列表）
- 弹窗/底部抽屉/长按菜单玻璃截图、「降低透明度」「关闭玻璃效果」开关截图
- 列表滚动帧率实测、API 26–30 无模糊降级截图

## 第四轮审查修复（v1.6.8）
1. 终端区域玻璃化收尾：`Terminal` 外加 `padding(horizontal=10dp, vertical=6dp)` + `clip(RoundedCornerShape(20dp))` + 玻璃描边（`Glass.borderBrush`），与顶栏/键盘栏统一；透明度滑杆实测 86% → 100%（`r4-term-alpha86.png` / `r4-term-alpha100.png`）。
2. 键盘栏按键改小胶囊：高度 40→34dp、水平内边距 12→9dp；默认顺序 Ctrl/Alt/Esc/Tab/方向键在前，片段/搜索移到最后，自定义排序设置保留。
3. 光标：Midnight 白色下划线光标真机截图 `r4-terminal-cursor.png`；测试中把「光标闪烁」打开会导致截图抓不到相位，验收截图前需关闭闪烁。
4. 设置页分组玻璃卡片：新增 `SettingsGroup`（分组标题 + `GlassCard`）+ `SettingsRow`/`SettingsSwitch` 统一右侧值 + 箭头 + 行间 1dp 分隔线（`onSurface` 8%）；截图 `r4-settings-{dark,light}.png`、`r4-tools-light.png`。
5. 「降低透明度」/「关闭玻璃效果」开关位置与效果：`r4-appearance-{switches,dim,noglass}.png`。
