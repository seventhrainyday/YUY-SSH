# M9 — 终端内搜索（评估 termlib + 无 fork 只读实现）

## 1. 评估：termlib 公开 API 能给什么
读取 `termlib 0.3.15` 源码（Apache-2.0）后确认可用性边界：

| API | 可见性 | 能否用来搜索 |
|---|---|---|
| `TerminalScreenState`（snapshot/scrollBy/getLine） | **internal** | 否（跨模块不可用） |
| `rememberTerminalScreenState(...)` | **internal** | 否 |
| `ScrollController` | **internal** | 否 |
| `TerminalWithAccessibility(...)` | **internal** | 否 |
| `TerminalEmulatorImpl.getSnapshot$lib()` | internal | 否 |
| `TerminalEmulator.getUrls()/getLastCommandOutput()` | public | 只能拿 URL / 上次命令输出，非全屏文本 |
| **`SelectionController`**（`onSelectionControllerAvailable` 回调拿到） | **public** | **✅ `selectAll()` + `copySelection(): String` 可拿全量文本** |
| 滚动控制（任意公开入口） | — | **无** |

结论：**不 fork 无法实现「自动滚动到匹配行」**；但可以拿到全量文本做「列匹配 + 复制」。

### 为什么选择不 fork
- termlib 带 **native 组件**：aar 内 `jni/<4 ABI>/libjni_cb_term.so`（libvterm JNI）。fork 要连 native 一起维护/重编（沙箱无 NDK、需自管 .so），且内部 API 众多、升级跟随成本高 —— 与收益不成比例。
- 故采用公开 API 的只读搜索；滚动定位留作后续（若坚持要，需 fork）。

## 2. 实现（无 fork）
- `TerminalSearch`（纯函数，可测）：`findMatches(text, query, ignoreCase)` → `List<TerminalMatch(lineNumber, column, lineText)>`（同一行多处也返回）；`countLinesWithMatches`
- `TerminalSearchDialog`：
  - 取文本：`SelectionController.selectAll()` → `copySelection()`（**先保存剪贴板、事后恢复**，尽量不污染用户剪贴板）
  - 输入查询 + 「忽略大小写」开关 → 「搜索」→ 列出匹配（行号 + 匹配行，等宽截断）
  - 点某一行 → **复制该行**到剪贴板；明确提示「term 库无公开滚动接口，无法自动滚到该行」
  - 空查询/无匹配/未就绪均有提示
- `TerminalScreen`：
  - `Terminal(...)` 传 `onSelectionControllerAvailable = { selectionController = it }`
  - 键盘栏新增 **「搜索」** 按钮（「片段」旁）→ 打开 `TerminalSearchDialog`

## 3. 测试（`./gradlew testDebugUnitTest` → 39 passed, 0 failed）
- `TerminalSearchTest`(3)：大小写不敏感多匹配、区分大小写/无匹配、同行多处匹配
- 其余 36 项回归全绿

## 4. 构建 / 验收
```
./gradlew assembleDebug        # BUILD SUCCESSFUL
./gradlew testDebugUnitTest    # 39 tests, 0 failures
```
APK: 42 MB, sha256 `d40f04c2…e44b34a`

## 5. 已知限制 / 真机验收点
- 搜索只读：**不能** 自动滚动到匹配行（需 fork 暴露内部 `TerminalScreenState`/`ScrollController`）
- 取文本走 `selectAll()+copySelection()`：会短暂改写系统剪贴板（已保存并恢复；Android 13+ 可能闪一次「已复制」提示）
- 搜索范围 = 该终端当前保留的 scrollback + 屏幕（受 termlib 保留行数上限约束）
- 真机：连一台机器，`dmesg | less` 后开「搜索」查关键词，应列出匹配行并可点按复制
