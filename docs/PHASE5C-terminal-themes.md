# 阶段五 5C — 终端主题扩容 / 预览选择器 / 字体 / 光标（v1.6.5）

## 终端主题（15 套）
- 原有 5 套 + Tokyo Night、Catppuccin Mocha、Catppuccin Latte、Nord、One Dark、Monokai、Rose Pine、Kanagawa、Everforest、Solarized Light
- 每套含 bg/fg/16 ANSI/cursor/selection + `source`（官方色板出处）；`TerminalThemes.contrastRatio/bodyContrast` 自检
- 对比度：14 套 ≥4.5:1；**Solarized Light 4.13:1**（官方 base0/base3），在 `lowContrastIds` 标注，选择器显示「低对比」徽标
- 渲染回归：`TerminalThemeRenderTest` 对 15 主题 × 2 断言背景像素 = 主题 background、明暗、正文对比度（30 个用例）

## 预览选择器（`ui/terminal/TerminalThemePicker.kt`）
- 2 列预览卡，渲染示例终端内容（彩色提示符、ls --color、代码、error）用该主题真实 ANSI 色
- 终端菜单：点选**实时预览到所有存活会话** → 「确认保存」持久化 / 「取消」还原
- 设置页共用同一选择器（无实时预览，确认即保存）

## 字体
- 内置 3 款 OFL-1.1 等宽字体：JetBrains Mono、Fira Code、Cascadia Code（res/font），+ 系统等宽兜底
- SAF 导入 TTF/OTF → 复制到 filesDir → `Typeface.createFromFile`
- `Terminal(typeface = …)` 生效；中文由系统字体回退，混排对齐真机截图验证（`5c_font_fira` 系列）
- licenses.md 已记 OFL-1.1

## 光标样式 / 闪烁
- termlib：`TerminalEmulator.setCursorOverride(style, blink)`（"block"/"underline"/"bar"，null 跟随终端 DECSCUSR），impl 更新快照 cursorShape/cursorBlink
- `AppSettings.terminalCursorStyle/terminalCursorBlink`；`SessionManager.applyCursorOverride` 遍历存活会话
- 终端菜单：「光标样式：块/下划线/竖线」（循环）与「光标闪烁：开/关」；真机验证下划线光标（`terminal-cursor-underline.png`）

## 未完成（如实）
- ~~「粗体用亮色渲染」开关~~ → 已做（termlib `var boldAsBright`，终端菜单「粗体亮色：开/关」）
- ~~行高 / 字间距调节~~ → 已做（termlib `lineHeightScale` / `letterSpacingEm`，终端菜单「行高…」「字间距…」）
- 自定义终端主题（编辑 16 色 / 导入导出 JSON / itermcolors）：仍未做（15 套内置 + 预览选择器已够用）
