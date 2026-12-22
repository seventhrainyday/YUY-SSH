# M6 — SFTP（浏览 / 上传 / 下载 / 在线编辑文本）

## 1. 引擎 SFTP 能力（`SshSessionHandle` 新增）
- `sftpList(path): List<SftpEntry>`（过滤 . / ..，目录在前，按名排序）
- `sftpRead(path): ByteArray`
- `sftpWrite(path, data)`（`put(..., OVERWRITE)`）
- `sftpDelete / sftpMkdir / sftpRename`
- 实现：每次操作 `session.openChannel("sftp")` → `ChannelSftp`，用 `sftpLock` 串行化，用完 disconnect
- `SftpEntry(name, path, isDir, size, modifiedAt)`

## 2. 接入
- `SessionManager.handleFor(connectionId): SshSessionHandle?`（拿活动会话句柄给 SFTP 页用）
- 终端顶栏新增 **「SFTP」** 按钮 → 路由 `sftp?connectionId={id}`

## 3. SFTP 页（`SftpScreen` / `SftpViewModel`）
- 顶部：当前路径（等宽）、刷新、「上传」（SAF `OpenDocument` 选文件 → 读字节 → 写到当前目录）
- 列表：`..` 上一级；目录点击进入；文件点击 → **在线编辑弹窗**（文本内容，等宽）
- 编辑弹窗：**保存**（sftpWrite 回写）、**下载到本地**（写入 app 私有 `filesDir/downloads/`，提示绝对路径）、取消
- 错误/提示横幅；未连接时提示「请先在终端连接该连接」

## 4. 测试（`./gradlew testDebugUnitTest` → 29 passed, 0 failed）
- `SftpIntegrationTest`（1，**进程内 MINA SSHD + SftpSubsystemFactory + VirtualFileSystemFactory**）：
  write→read（含中文 UTF-8 往返）→list（文件+目录）→mkdir→rename→delete 全链路
- 其余回归全绿（引擎/认证/跳板/密钥/指纹/加密/连接/片段/端口转发/脚手架）

## 5. 构建 / 验收
```
./gradlew assembleDebug        # BUILD SUCCESSFUL
./gradlew testDebugUnitTest    # 29 tests, 0 failures
```
APK: 38 MB, sha256 `22645da3…f7201c`
新增 test-only 依赖 sshd-sftp（Apache-2.0，不打包进 APK）；运行时依赖不变

## 6. 真机验收项（沙箱无法代验）
- 连接后在终端点「SFTP」：浏览目录、进入/返回；点文件编辑并保存回服务器
- 上传：系统文件选择器选文件上传到当前目录
- 下载（MVP）：写入 app 私有 filesDir/downloads（后续可接 SAF 导出/分享）
- 剩余：M7 应用锁 / 加密导出导入 / ssh_config 导入；终端内搜索
