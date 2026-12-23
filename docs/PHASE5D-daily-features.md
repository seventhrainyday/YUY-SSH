# 阶段五 5D — 日常体验功能（进行中）

| 功能 | 状态 | 说明 |
|---|---|---|
| OSC 52 剪贴板写入 | ✅ 完成 | 默认关；设置→安全可开，附风险提示；`SessionManager` 接 termlib `onClipboardCopy` |
| 鼠标模式开关 | ✅ 完成 | 终端菜单「鼠标模式」；触摸 → SGR `ESC[<0;col;rowM/m`，基于 `emulator.dimensions` 换算单元格 |
| 会话日志录制导出 | ✅ 完成 | 每会话 `logBuffer`，`stripAnsi()` 去 CSI/OSC，顶栏「● 录制中」指示，停止后 SAF `CreateDocument` 导出 `.log` |
| 全局命令面板 | ⬜ 未做 | 计划：主机页搜索升级为面板（主机/片段/工具动作统一搜索） |
| 桌面快捷方式 / 小部件 | ⬜ 未做 | 计划：`ShortcutManagerCompat` 动态快捷方式（收藏/最近 4 台）+ Glance 小部件 |
| 横屏 / 大屏分屏 | ✅ 完成 | `screenWidthDp ≥ 720` 且 ≥2 会话时 Row 并排两个 Terminal（键盘只给活动会话，点击右窗切为活动）；**仅编译与单测通过，未在真机/横屏模拟器上实测** |

## 已知限制（如实）
- 上述三项 5D 功能未实现，README 不宣称完成。
- 真机验收（搜狗/百度/讯飞/Gboard 多输入法、二维码摄像头扫码、六类连接矩阵）全部**未验证**；仅 Redroid 模拟器 + Gboard 做过部分输入法验证。
