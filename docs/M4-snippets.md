# M4 — 命令片段（分类 / 一键发送到当前会话）

## 1. 数据层
- `SnippetEntity(id, category, title, command, sortOrder)`，表 `snippets`
- `SnippetDao`：`observeAll()`（按 category, sortOrder, title 排序）、insert/update/delete
- `SnippetRepository`：observeAll / save / delete
- AppDatabase 升到 **v3**（新增 snippets 表）+ DI 提供 SnippetDao

## 2. 片段管理页 `SnippetsScreen`
- 入口：**设置 → 命令片段**
- 按分类分组列表；FAB 新建；点条目编辑；弹窗含 分类/名称/命令 + 删除
- `SnippetsViewModel`（StateFlow 观察列表）

## 3. 终端内一键发送
- 键盘栏新增 **「片段」** 按钮 → 弹出 `SnippetPickerDialog`（按分类列出）
- 点某个片段 → `TerminalViewModel.sendSnippet(command)` → `SessionManager.sendSpecial(activeId, command + "\r")`
  （写入当前活动会话并回车）
- TerminalViewModel 注入 `SnippetRepository`，暴露 `snippets: StateFlow`

## 4. 登录自动执行
- 已由 M1/M2 的「登录后自动执行命令」(`ConnectionEntity.postLoginCommand`) 覆盖：
  连接建立后自动写入命令+CR。片段库与之解耦（片段为手动一键发送）。

## 5. 测试（`./gradlew testDebugUnitTest` → 24 passed, 0 failed）
- 新增 `SnippetDaoTest`（2，Robolectric 真 Room 内存库）：按分类排序的插入/观察；更新与删除
- 其余回归全绿（引擎/认证/跳板/密钥/指纹/加密/Room 连接/脚手架）

## 6. 构建 / 验收
```
./gradlew assembleDebug        # BUILD SUCCESSFUL
./gradlew testDebugUnitTest    # 24 tests, 0 failures
```
APK: 38 MB, sha256 `dc9dba89…9e2b06`
无新增运行时依赖（仍 162 坐标，全宽松许可）

## 7. 真机验收项（沙箱无法代验）
- 设置→命令片段：新建/编辑/删除/分类分组
- 终端键盘栏「片段」→ 点选把命令发到当前会话并执行
- 剩余：M5 端口转发、M6 SFTP、M7 应用锁/加密导出/ssh_config 导入；终端内搜索
