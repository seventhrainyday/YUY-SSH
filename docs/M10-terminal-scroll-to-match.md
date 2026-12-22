# M10 — 终端搜索「滚动到匹配」：评估 + termlib fork

## 1. 评估（为什么必须 fork）
- 上游 0.3.15 与 0.4.0：`TerminalScreenState` / `ScrollController` / `ScrollbackHistory` 全是 `internal`；
  0.4.0 新增公开 `TerminalAccessibilityController`，但只有 startReview/resume 等，没有 search/滚动；
  内置 a11y 搜索 UI 仅在 `TerminalAccessibilityOptions(showControls=true)` 时出现（英文无障碍控件）。
- `TerminalEmulator` 无滚动接口（只有 getUrls/getLastCommandOutput）。
- 结论：**不 fork 拿不到「读全量文本 + 设定滚动位置」的公开通道**。

## 2. fork 方案（最小改动）
- 新建 Gradle 模块 `:termlib-fork`（`com.android.library` + compose + parcelize 插件），
  内容 = termlib 0.3.15 的 46 个源文件 + aar 的 `res/` 多语言资源 + `jniLibs/<4 ABI>/libjni_cb_term.so`
  （Apache-2.0，保留原版权头；见 `termlib-fork/README.md`）。
- **唯一代码改动**：
  1. 新增公开接口 `TerminalSearchBridge`：`lineTexts()`、`scrollbackSize`、`rows`、`scrollbackPosition`、`scrollBy(delta)`。
  2. `Terminal.kt`：公开 `Terminal(...)` 与内部 `TerminalWithAccessibility(...)` 加
     `onSearchBridgeAvailable: ((TerminalSearchBridge) -> Unit)? = null`；在
     `rememberTerminalScreenState` 之后用 `remember(terminalEmulator)` 构造 bridge（读 snapshot /
     调 scrollBy），`SideEffect` 回调。
  3. 未公开任何内部类型（TerminalSnapshot/TerminalLine 仍 internal）。
- app：`implementation("org.connectbot:termlib:0.3.15")` → `implementation(project(":termlib-fork"))`；
  `settings.gradle.kts` include 该模块；root plugins 加 `kotlin.plugin.parcelize`。

## 3. app 侧
- `TerminalScreen`：`Terminal(..., onSearchBridgeAvailable = { searchBridge = it })`
- `TerminalSearchDialog(bridge)`：
  - 搜索：`bridge.lineTexts().joinToString("\n")` → `TerminalSearch.findMatches`
  - **点匹配行 → 计算 delta → `bridge.scrollBy(delta)` → 关闭对话框（视口滚到该行）**
  - 滚动定位算法（纯函数，可测）：`TerminalSearch.scrollDeltaFor(scrollbackSize, rows, currentPos, absLine)`
    = `(scrollbackSize - (absLine - rows/2).coerceIn(0, scrollbackSize)) - currentPos`
- 不再需要 SelectionController/copySelection（去掉剪贴板副作用）。

## 4. 测试（`./gradlew testDebugUnitTest` → 40 passed, 0 failed）
- `TerminalSearchTest` 新增 `scroll_delta_centers_target_line`（居中/顶部/底部/相对/无回滚/零行）
- 其余 39 项全绿
- 构建：fork 46 源文件 + app 全部编译通过；APK 内含 `lib/<abi>/libjni_cb_term.so`（4 ABI）

## 5. 构建 / 验收
```
./gradlew assembleDebug        # BUILD SUCCESSFUL
./gradlew testDebugUnitTest    # 40 tests, 0 failures
```
APK: 36 MB, sha256 `63acb289…a111c73`
许可：termlib-fork = Apache-2.0（本地 fork，原版权头保留；README 记录 diff 与升级步骤）

## 6. 真机验收项（沙箱无法代验）
- 连机后跑 `dmesg | less` 等产生回滚；键盘栏「搜索」→ 输入关键词 → 列出匹配 → 点某行 → **视口滚动到该行**
- 搜索后回到底部：`scrollToBottom`/上滑手势正常
- 升级上游时重放 fork diff（README 有步骤）
