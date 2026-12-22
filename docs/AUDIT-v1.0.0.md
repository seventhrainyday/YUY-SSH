# YUY-SSH v1.0.0 审计报告 + 差距清单（写于阶段一开工前）

审计对象：commit `80ff1ff`（v1.0.0，versionCode 3）
方法：通读 `app/src/main/java`（66 个 .kt，约 5.8k 行）+ docs/ + README；`./gradlew clean assembleDebug testDebugUnitTest`。

## 0. 构建与测试基线
- `./gradlew clean assembleDebug testDebugUnitTest` → **BUILD SUCCESSFUL**
- 测试：**16 个测试类 / 40 个测试，0 失败**
  - 端到端（MINA SSHD 进程内）：JschEngine 3、AuthAndJump 3、Forward 2、Sftp 1
  - 纯逻辑：HostKeys 3、KeyGen 3、CipherRoundTrip 4、PinHasher 1、PassphraseCrypto 3、BackupCodec 1、SshConfigParser 2、TerminalSearch 4
  - DAO（Robolectric）：ConnectionDao 5、PortForwardDao 2、SnippetDao 2；ScaffoldSanity 1
- **没有 UI 测试、没有截图、没有真机/模拟器验证**（沙箱无 `/dev/kvm`、无 emulator）。
  → 结论：40 个测试只覆盖引擎/加密/DAO/纯函数，**覆盖不到任何你抱怨的界面/交互问题**。

## 1. 判定总览（README 宣称 vs 实际）

| 能力 | 判定 | 说明 |
|---|---|---|
| 连接 CRUD / 搜索 / 分组 / 标签 / 收藏 | 真能用 | 列表+编辑页有 |
| 到期日 / 商家 / 地区 / 备注 / 登录后命令 字段 | 半成品 | 字段能存能编；**到期无任何提醒/倒计时**；**登录后命令从未被发送** |
| **最近使用** | **只是打勾** | `ConnectionDao.touchLastUsed` 定义了但**全仓库无人调用**；排序用了 lastUsedAt 却永远是 null |
| 认证：密码 / 私钥生成导入 / keyboard-interactive | 真能用 | 有端到端测试 |
| 主机指纹 TOFU + 变更警告 | 真能用 | 有测试 |
| 多级 ProxyJump / SOCKS5 / HTTP 代理 | 真能用 | 有测试；**但代理只能在编辑连接时新建，无独立管理** |
| 终端 xterm-256color / 真彩 / 中文 / 复制 / 多标签 / 重连 / keepalive | 真能用（未真机验） | termlib + JSch；**无字号/主题/回滚行数设置** |
| 终端内搜索（滚动到匹配） | 真能用（fork 桥） | `TerminalSearchTest` 4 项；无 UI 测试 |
| 键盘栏 Esc/Tab/Ctrl/Alt/方向/PgUp/PgDn/符号 | 真能用 | **单行固定顺序，无两行布局/自定义排序** |
| 命令片段：分类 / 一键发送 | 真能用 | **无搜索/收藏/变量/危险确认** |
| 片段「登录自动执行」 | **只是打勾** | `SnippetEntity` 无 autoRun 字段，`SessionManager` 里没有任何 snippet 逻辑 |
| 端口转发 local/remote/dynamic + autoStart | 引擎真能用 | 有测试；**无运行时状态/手动启停/浏览器打开** |
| SFTP | **半成品~基本不能用** | 见 §2 逐条 |
| 应用锁 PIN + 指纹 + 切后台自动锁 | 真能用（未真机验） | 无「锁定时长/防截屏/剪贴板清理」 |
| 加密导出/导入（PBKDF2+AES-GCM）+ ssh_config 导入 | 真能用 | 备份含 连接/片段/已知主机/代理/转发；无 UI 单测 |
| 已知主机管理界面 | 缺 | 只有 TOFU 弹窗；无列表/删除/变更记录 |
| 密钥库（Identities 独立管理） | 缺 | 只能在连接编辑页生成/导入 |
| 主机详情页 / 测试连接诊断 / 主机状态卡 / 二维码 / 到期提醒 | 缺 | 全未做 |

## 2. SFTP 逐条核对（你列的问题，全部复现成立）

| 你反馈的问题 | 代码证据 | 判定 |
|---|---|---|
| 只能从已连接终端进 | 唯一入口 `TerminalScreen` 的「SFTP」按钮（`onOpenSftp`）；`SftpViewModel.handle() = sessions.handleFor(connectionId)` 无会话即报「未连接」 | ✅ 成立 |
| 初始路径写死 `/` | `SftpViewModel.init { refresh("/") }` | ✅ 成立 |
| 无家目录 / 面包屑 / 路径输入 / 返回上级 | 只有 `goUp()`，`path` 单行文本显示 | ✅ 成立 |
| 上传/读取整文件进内存 | `sftpRead = ch.get(path).readBytes()`；上传 `contentResolver…readBytes()` → `sftpWrite(path, bytes: ByteArray)` | ✅ 成立 |
| 无进度/速度/剩余/取消/重试/队列 | `SftpUiState` 只有 loading 布尔 | ✅ 成立 |
| 无临时文件→改名 | `ch.put(stream, path, OVERWRITE)` 直接覆盖 | ✅ 成立 |
| 「下载」只写 app 私有目录，内容来自编辑框 | `downloadCurrent()` 用 `state.editingContent.toByteArray()` 写 `filesDir/downloads` | ✅ 成立（不是远程字节） |
| handle 为空仍提示成功 | `saveEdit/upload` 里 `handle()?.sftpWrite(...)` 空指针被吞，随后仍 `message="已保存/已上传"` | ✅ 成立（**假成功**） |
| 缺 新建文件夹/文件/重命名/删除/chmod/详情/多选 | 引擎有 `sftpDelete/sftpMkdir/sftpRename` 但**无任何 UI 调用**；**完全没有** chmod/stat/chmod/detail | ✅ 成立 |
| 列表：图标/人类可读大小/时间/搜索/排序/隐藏文件/符号链接 | 仅 Folder vs 通用文件图标；大小 `"${e.size} B"` 原字节；无时间；无搜索/排序/隐藏开关；符号链接未处理（只看 `attrs.isDir`） | ✅ 成立 |
| 在线编辑：无大小上限/不判二进制/未保存提醒 | `openFile` 全量 `String(bytes, UTF_8)` 直接进编辑框 | ✅ 成立 |
| 无覆盖确认 | 直接 OVERWRITE | ✅ 成立 |
| 错误提示不分类 | 直接 `e.message ?: "…失败"` | ✅ 成立 |
| 无 SFTP 子系统诊断 / SCP 兜底 | 无 | ✅ 成立 |

## 3. 其他结构性问题（阶段二/三范围，先记录）
- 底部导航只有 2 页（连接 / 设置）。片段→设置里一个按钮；端口转发→连接编辑页里一个按钮；无「工具」页。
- 无统一设计系统（`ui/theme` 仅 1 套 darkColorScheme；无 typography/间距令牌；图标混用 material-icons）。
- 无主机详情页；卡片只有 star + edit 两个 icon；无长按/左滑/多选；无在线状态/延迟。
- 无设置页分组（外观/终端/安全/数据/关于），当前是几个全宽按钮。
- 无 连接测试诊断、无 到期提醒、无 状态卡、无 密钥库/已知主机/代理 管理页。
- 版本号/README 有些地方还写着「MVP」；README 与实现核对后需要修正（见 §1）。

## 4. 关于「数据库迁移 / 备份兼容」现状
- `AppDatabase version = 4`，**当前无任何 Migration 对象**；`AppModule` 里是
  **`fallbackToDestructiveMigration()`**（`di/AppModule.kt:32`）。
  → 隐患坐实：只要升 version 不写迁移，**老用户连接/凭据会被清空**。阶段一/后续任何 schema 变更都必须先补
  `Migration(4, 5)` 等并写迁移测试（Robolectric 真 Room），去掉 destructive fallback。
- 备份格式 `BackupData(version=2)` 为 org.json 手写；兼容策略：新增字段用 `opt*` 默认值即可。

## 5. 阶段一 实施方案（待你确认取舍后开工）

目标：**SFTP 变成真正能用的文件管理器**。建议拆成 1 个 commit（含构建 + 单测 + 截图）。

### 5.1 引擎层（`ssh/` 新增）
- `SftpClient` 独立接口/实现（不复用终端 `SshSessionHandle`）：自己开一条 SSH 连接（`JschEngine.openSftp(connection, credentials)`），
  支持 `realpath(".")`、`ls(attrs)`、`stat/lstat`、`chmod`、`mkdir`、`rename`、`rm`、`rmdir`、
  **流式** `get(path, OutputStream, progress)` / `put(InputStream, path, progress)`、`stat` 校验。
- 复用 `SessionManager` 现有的建连配置和 TOFU/knownhost 校验（抽 `SshConnector`）。
- 错误分类：`SftpError`（NoSubsystem / PermissionDenied / Disconnected / Timeout / NoSpace / NotExist / Other）。
- 传输进度回调：`(bytes: Long, total: Long?, phase: String) -> Unit`，支持 `CancellationException` 取消。
- `Sftp` 子系统探测：`openChannel("sftp")` 失败时识别 `SSH_MSG_CHANNEL_FAILURE`/异常 → 归为 NoSubsystem。

### 5.2 UI 层
- `SftpScreen` 重做：无人驾驶路径（刷新、面包屑、路径输入、上级、家目录）、隐藏文件开关、排序、搜索、
  图标按类型、人类可读大小、时间、多选、长按菜单（重命名/删除/chmod/详情/下载/分享）。
- 传输队列 & 底部任务条（全局，不随页面切换中断），有进度/速度/ETA/取消/重试。
- 上传：SAF `OpenDocument`；先传 `name.part` 再 rename（成功再替换）。
- 下载：SAF `CreateDocument` 直接写远程原字节；「分享」= 先落 app cache 再 `ACTION_SEND`（FileProvider）。
- 在线编辑：仅文本（检测 NUL/UTF-8 失败/大小 > 2MB → 提示拒绝/只读）；保留 `\r\n`；未保存退出提醒。
- 入口：主机卡片长按菜单 + 主机详情页 + 终端菜单三处可进；未连接自动建独立连接。
- 错误：统一错误条 + 「复制详情」；按 `SftpError` 给中文人话 + 解决指引。

### 5.3 测试（新增）
- 引擎（MINA SSHD）：无 SFTP 子系统、权限不足、符号链接、中文文件名、流式大文件（≥200MB 用临时文件/阈值可调）、
  传输中断（中途断连）、stat 校验、chmod、临时文件→rename、超时。
- 纯逻辑：人类可读大小、排序/过滤/搜索、文本/二进制判定、路径面包屑。
- 迁移：`Migration(4,5)` 测试（Robolectric 真 Room）。
- 传输队列：取消/重试/进度状态机。

### 5.4 版本号
- 阶段一 → **1.1.0 (versionCode 4)**；README、docs 同步更新（只写真实完成内容）。

## 6. 待你确认的取舍（3 个）
1. **SFTP 连接策略**：默认「专用独立 SSH 连接」（每进 SFTP 新建一条独立 session，不受 MaxSessions=1 影响，
   终端断开也不影响文件管理；退出 SFTP 断开）。备选：复用终端会话（省资源但可能撞 MaxSessions）。
   → **推荐：独立连接**（更符合你「不必先在终端连接」的前提）。
2. **SCP 兜底**：先做「无 SFTP 子系统」的明确诊断+解决指引（如 Alpine 装 `openssh-sftp-server`）；
   SCP 兜底（exec 通道跑 `scp -t/-f`）风险高（依赖服务器 scp 实现、老 Dropbear 差异），
   → **推荐：阶段一只做诊断指引，SCP 兜底留作可选后续**（如你要求「必须做」我再做）。
3. **截图**：沙箱无 `/dev/kvm`、无 emulator，**无法跑真机/模拟器**。→ **推荐**：我用 Robolectric 原生图形
   把真实 Compose 页面渲染成 PNG 当截图（标注「非真机」）；你验收时再在真机过一遍。
   （备选：我列页面清单，你在本地截真机图。）
