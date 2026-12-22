# termlib-fork

本地 fork 自 **org.connectbot:termlib 0.3.15**（ConnectBot terminal，作者 Kenny Root，
许可证 **Apache-2.0**，见 https://github.com/connectbot/termlib ）。原始版权与许可证头
保留在各源文件中（`src/main/java/org/connectbot/terminal/*.kt`）。

## 为什么 fork

PocketSSH 需要「终端内搜索 + 滚动到匹配行」。上游 0.3.15（以及 0.4.0）的
`TerminalScreenState` / `ScrollController` / `TerminalAccessibilityController`
均未公开可用的「读全量文本 + 设定滚动位置」的 API（`TerminalScreenState`、
`ScrollController` 为 `internal`）。经评估后采用最小 fork。

## 与上游 0.3.15 的差异（唯一改动）

1. 新增公开接口 `TerminalSearchBridge`（`TerminalSearchBridge.kt`）：
   - `lineTexts(): List<String>`（scrollback + 当前屏幕的每行文本）
   - `scrollbackSize` / `rows` / `scrollbackPosition`
   - `scrollBy(delta)`
2. `Terminal.kt`：
   - 公开 `Terminal(...)` 新增可选参数 `onSearchBridgeAvailable: ((TerminalSearchBridge) -> Unit)? = null`
   - 内部 `TerminalWithAccessibility(...)` 新增同名参数并透传
   - 在 `val screenState = rememberTerminalScreenState(terminalEmulator)` 之后，用
     `remember(terminalEmulator)` 构造一个 `TerminalSearchBridge` 匿名实现（直接读
     `screenState.snapshot` / `screenState.scrollbackPosition`，调用 `screenState.scrollBy`），
     并在 `SideEffect { onSearchBridgeAvailable?.invoke(searchBridge) }` 中回调。
3. 其余 45 个源文件、资源（`res/`，取自 aar）与 native 库
   （`jniLibs/<abi>/libjni_cb_term.so`，取自 aar）**未作任何修改**。

未公开任何内部类型（`TerminalSnapshot`/`TerminalLine` 保持 `internal`）。

## 构建

`settings.gradle.kts` 里 `include(":termlib-fork")`；`app` 原来依赖
`org.connectbot:termlib:0.3.15` 改为 `project(":termlib-fork")`。
模块 plugins：`com.android.library` + `org.jetbrains.kotlin.plugin.compose` +
`org.jetbrains.kotlin.plugin.parcelize`（TerminalSnapshot 用 @Parcelize）。
依赖：androidx.core:core-ktx、compose（bom 2026.09.00）、org.slf4j:slf4j-api。

## 升级上游时

用新版本 sources jar 覆盖 `src/main/java` + 重新拷 aar 的 `res/` 与 `jniLibs/`，
再重放上面第 1、2 点的改动（约 25 行）。检查 `rememberTerminalScreenState` /
`TerminalScreenState` 的字段是否变化。
