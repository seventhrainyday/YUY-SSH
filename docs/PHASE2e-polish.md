# 阶段二（第 5 部分）— 收尾：左滑/触感/动效/键盘排序/宽屏双栏（v1.3.0，阶段二完成）

## 主机列表
- **左滑快捷操作**：主机卡向左滑 → 露出「连接」操作并触发（`SwipeToDismissBox`，滑动后回弹；多选态禁用）
- **长按触感反馈**（`HapticFeedbackType.LongPress`）
- **选择栏显隐动画**（`AnimatedVisibility` fade）

## 终端
- **键盘按键自定义排序**：终端菜单「键盘栏按键…」→ 弹窗 ↑/↓ 调整顺序、恢复默认、保存（持久化到 `AppSettings.keyboardKeyOrder`）；
  新顺序同时作用于单行/两行键盘栏
- 按键点击 **触感反馈**（`HapticFeedbackType.TextHandleMove`，受 `AppSettings.haptics` 控制）
- **连接横幅显隐动画**（`AnimatedVisibility` 展开/淡入）

## 宽屏适配（平板/横屏）
- `ConnectionsScreen`：屏幕宽 ≥ 840dp → **双栏**：左主机列表、右主机详情（复用 `HostDetailContent`），点卡片在右侧显示详情；否则保持单栏导航。
- `HostDetailScreen` 抽出无状态 `HostDetailContent(host, status, ...)`，供双栏复用。

## 系统字体缩放
- 全部文字用 `sp`（MaterialTheme Typography），随系统「字体大小」缩放；本次无改动（沿用）。**未做**应用内额外缩放倍率。

## 测试 / 产物
- `./gradlew testDebugUnitTest` → **75 tests, 0 failed**（新增 `TerminalKeyOrderTest`）
- 版本 1.3.0（versionCode 9）

## 阶段二状态：完成（1.2.0 → 1.3.0）
设计系统（深浅色 + 5 终端主题）· 四页导航（主机/会话/工具/设置）· 设置分组 · 主机列表重做 · 主机详情 ·
连接编辑三段 + 分阶段测试连接 · 终端页打磨（顶栏收起/菜单/重连横幅/标签状态/键盘两行/字号/主题）·
左滑/触感/动效 · 键盘按键排序 · 宽屏双栏。

> 说明：截图仍为 Robolectric 渲染（非真机）；真机验收清单待跑。阶段三（密钥库/已知主机/代理/到期提醒/状态卡…）未开始。
