# 阶段一 — SFTP 成为真正能用的文件管理器（v1.1.0）

依据：`docs/AUDIT-v1.0.0.md`（差距清单）；取舍已确认：
① SFTP 用**专用独立 SSH 连接**；② 无 SFTP 子系统只做**诊断+指引**（不做 SCP 兜底）；③ 截图用 **Robolectric 渲染**（非真机）。

## 1. 引擎层（`ssh/`）
- 新增 **`SftpSession`** 接口（`SftpSession.kt`）：`home/realpath/list/stat/mkdir/rename/delete/chmod/download/upload/close`；
  流式 `download(path, OutputStream, onProgress)`、`upload(path, InputStream, total, onProgress)`；`onProgress` 返回 false 即取消（抛 `SftpCancelledException`）。
- **`JschEngine.openSftp(config, verifier)`**：为 SFTP 单开一条 SSH 连接（支持 jumpChain/proxy/TOFU），再开 `ChannelSftp`；
  与终端会话完全独立（不受 MaxSessions=1 影响）。
- **`SftpErrors`**：错误分类 `NO_SUBSYSTEM / PERMISSION_DENIED / NOT_FOUND / DISCONNECTED / TIMEOUT / NO_SPACE / OTHER`，
  中文人话 + 解决方案（无子系统给 Alpine `apk add openssh-sftp-server` 指引）。
- `SftpEntry` 扩展：`permissions / isSymlink / linkTarget / ownerId / groupId`；
  **符号链接**用 `readlink` + `stat` 跟随目标判断是文件还是目录。
- **`ConnectionConfigFactory`**：从连接+凭据+代理+跳板生成 `SshConnectConfig`（供 SFTP 独立连接复用）。

## 2. 会话与传输（`session/`）
- **`SftpManager`**（@Singleton）：按 connectionId 缓存 SFTP 会话（引用计数，传输队列可持有 → 切页不中断）；
  自带 host-key TOFU 提示流（`hostKeyPrompt`）。
- **`SftpTransferManager`**（@Singleton）：全局传输队列（单 worker，`Channel`）。
  `enqueueUpload/ enqueueDownload / cancel / retry / remove / clearFinished`；
  记录进度、速度、ETA；上传写完后 `stat` 校验大小，不符判失败；失败可重试；任务进度用 StateFlow 暴露。

## 3. UI（`ui/sftp/`）
- **`SftpScreen` 重写**：入口三处（主机卡片上的文件图标 / 终端顶栏「SFTP」/ 后续详情页）；
  未连接自动建独立连接（并在顶部显示连接中/失败+重试）。
- 顶部：面包屑（可点）、刷新、搜索、更多菜单（新建文件夹/新建文件/上传/回主目录/上级/排序）。
- 列表：类型图标、人类可读大小、修改时间、软链接 → 标记、多选（Checkbox）、长按动作菜单。
- 底部 **传输条**（进度 + 大小）→ 点击看任务列表。
- 上传：SAF `OpenDocument`；目标已存在 → **覆盖/改名保存/跳过** 对话框；
  上传走 `SftpTransferManager`（流式，不读进内存）。
- 下载：SAF `CreateDocument` 写远程原字节（不是编辑框内容！）；多选批量 → `OpenDocumentTree` 逐文件创建后入队；
  「分享」→ 下载到 cache + FileProvider `ACTION_SEND`（新增 manifest provider + `res/xml/file_paths.xml`）。
- 在线编辑：`stat` 限 2MB、`isProbablyText` 判二进制；保留 `\r\n`；
  保存 = 写 `*.yuy-tmp` → rename 覆盖 → `stat` 校验大小；未保存退出弹确认。
- 错误显示中文提示；`dismissError`。

## 4. 测试（`./gradlew testDebugUnitTest` → **54 passed / 0 failed**）
新增 14 项：
- `SftpFormatTest`(6)：人类可读大小、权限 rwx/octal、文本判定、过滤/排序、面包屑/父子路径、图标类型。
- `SftpSessionIntegrationTest`(8, MINA SFTP)：home/realpath、list/stat、mkdir/rename/chmod/delete、中文文件名、
  符号链接跟随目标、8MB 流式上传下载（进度+内容一致）、取消、权限不足、无 SFTP 子系统、关闭后操作。
- `SftpScreenshotTest`(2, Robolectric NATIVE)：渲染真实 `SftpContent` → `docs/screenshots/sftp-list-dark.png`、`sftp-selection-dark.png`。

## 5. 构建 / 产物
```
./gradlew assembleDebug        # BUILD SUCCESSFUL
./gradlew testDebugUnitTest    # 54 tests, 0 failed
```
版本 **1.1.0（versionCode 4）**；APK：`app/build/outputs/apk/debug/app-debug.apk`

## 6. 已知限制（阶段一范围）
- 截图为 Robolectric 渲染（非真机）；真机需按验收清单复核。
- 未做 SCP 兜底（已确认只做诊断+指引）。
- 重命名/删除等动作走串行 IO；未做并发多传输（队列串行，简单稳妥）。
- 传输队列为进程内（杀进程即丢，未做持久化）。
- Room 无 schema 变更（版本仍 4）；`fallbackToDestructiveMigration` 隐患仍在，待阶段三改 schema 时一并补 Migration+测试。
- 「最近使用 / 登录后命令 / 片段登录自动执行」3 个 v1.0.0 遗留死功能本阶段**未修**（属阶段二/三范围，README 已撤下不实宣称）。
