# 阶段二（第 4 部分）— 终端页打磨（v1.2.3）

## 顶栏
- **可收起（沉浸）**：顶栏右上「收起顶栏」→ 只剩一条细栏「▾ 显示工具栏」+ 状态；点它恢复
- 顶栏右侧 **MoreVert 菜单**收纳：文件(SFTP) / 命令片段 / 搜索 / 字号 ± / 终端主题… / 保持屏幕常亮 / 键盘栏两行 / 立即重连 / 断开连接
- **标签页显示连接状态**：每个标签前有色点（绿=已连接，红=断开，灰=其它）

## 连接横幅（`SessionUi` 新增 retryCount / retryAtMs）
- `Connecting` → 「正在连接…」+ 进度条
- `Reconnecting` → 「连接断开，N 秒后自动重连（第 k 次）」+ **立即重连** / **取消**（倒计时每 250ms 刷新）
- `Disconnected` → 错误色横幅「已断开 · 原因」+ **重连**
- `SessionManager` 新增：`reconnectNow(id)`（跳过等待立即重拨 / 已连接则重拨）、`cancelReconnect(id)`（停止自动重连，保留标签）
  重连等待改为可唤醒的 `withTimeoutOrNull`（不再死等 `delay`）

## 终端选项（来自 AppSettings，可菜单直接改）
- 字号 ±（8–24sp，实时改 `initialFontSize`）、终端主题（5 套，弹窗选择，含色块预览）
- 保持屏幕常亮、键盘栏两行（开关）
- **键盘栏两行**：第一行 片段/搜索/Ctrl/Alt + Esc/Tab/方向，第二行 PgUp/PgDn/Home/End/符号

## 测试
- `./gradlew testDebugUnitTest` → **72 tests, 0 failed**（新增 `RetryCountdownTest`）
- 版本 1.2.3（versionCode 8）

## 阶段二仍剩
左滑快捷操作、键盘按键自定义排序、系统字体缩放、平板/横屏双栏、动效与触感。
