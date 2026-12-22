# 阶段五 5A — 终端主题切换无效修复（v1.6.1）

## 根因
`TerminalScreen` 切换主题时只调 `emulator.setAnsiPalette()`；`SessionManager` 创建 emulator 时把
`defaultForeground/defaultBackground` 写死为 Midnight 的值。普通输出（默认色）永远走那对写死的颜色，
所以换主题只有 ANSI 彩色部分变化，背景/正文几乎看不出变化。

## 修复
- `TerminalThemes.applyTo(emulator, theme)`：调 termlib 的 `applyColorScheme(ansi, fg, bg)` **一次应用完整配色**
- 新建会话：按当前 `appSettings.terminalThemeId` 的 `foreground/background` 初始化 emulator（不再写死）
- 切换主题：`SessionManager.applyTerminalTheme(themeId)` 遍历**所有存活会话**应用（不只当前标签）；
  `TerminalScreen` 的 `LaunchedEffect(terminalThemeId)` 调它
- 光标/选中色随主题：`TerminalTheme` 新增 `cursor`（实色光标）与 `selection`（半透明选区，
  前景 alpha 0.32）；termlib 新增 `cursorColor` 参数 → `TerminalInversion.cursorPath/drawCursorPath`
  （指定光标色时画实色块，不指定仍走原来的像素反色光标）；
  `Terminal(...)` 传 `selectionBackgroundColor/selectionForegroundColor/cursorColor`

## 回归测试（`TerminalThemeRenderTest`，Parameterized × 5 主题 × 2 = 10 个）
- 每套主题渲染终端示例内容 → 读截图像素断言**背景像素 == theme.background**；
  `light` 主题额外断言亮度 > 0.7，暗色断言 < 0.25
- 每套主题正文对比度 ≥ 4.5:1
- 截图输出 `docs/screenshots/theme-<id>.png`

## 真机对比截图（Redroid Android 13 x86_64，同一终端内容 Midnight/Dracula/Light）
- `docs/screenshots/theme-midnight-real.png` 背景 ≈ #0B0F14
- `docs/screenshots/theme-dracula-real.png` 背景 ≈ #282A36
- `docs/screenshots/theme-light-real.png` 背景 #F6F8FA（浅色）

## 测试
`./gradlew testDebugUnitTest` → 122 tests / 0 failed（新增 10）
版本 1.6.1（versionCode 21）
