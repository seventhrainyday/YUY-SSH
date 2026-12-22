# YUY-SSH — 架构 / 许可证 总报告 + 真机验收清单

> **当前版本：1.6.0（versionCode 20）** · 阶段一（SFTP）→ 阶段二（界面）→ 阶段三（功能）→ 阶段四（可信交付 4A–4E）已完成。
> 本文件 1–7 节是 v1.0.0 时期写下的架构基线（多数仍成立；Room 已 v6、备份已 v3、新增 identities /
> camera / work / zxing 等），**最新状态以 README 与 docs/PHASE4*.md、docs/HOTFIX-ime.md 为准**。
> 真机验收清单见 `docs/DEVICE-ACCEPTANCE.md`。


版本：1.0.0（versionCode 3） · 包名 `com.yuy.ssh` · minSdk 26 / targetSdk 37 / compileSdk 37
APK（release）：29 MB `sha256 5f5abd21…eb15646f` · 单测 40 · 仓库 github.com/seventhrainyday/YUY-SSH

---

## 1. 架构总览

### 模块
| 模块 | 说明 |
|---|---|
| `:app` | Android 应用（Kotlin + Compose Material3，深色优先） |
| `:termlib-fork` | termlib 0.3.15 的本地 fork（Apache-2.0，46 源文件 + res + 4 ABI native `.so`），仅加公开 `TerminalSearchBridge` 供搜索/滚动 |

### 工具链
Gradle 9.9.4 · AGP 9.5.3（内置 Kotlin，移除 `kotlin.android`）· Kotlin 2.4.21 · Compose 插件 2.4.21 ·
Compose BOM 2026.09.00 · KSP 2.3.16 · Hilt 2.61 · Room 2.8.5 · JDK 21（jvmTarget 17）。

### 分层与关键类（`app/src/main/java/com/yuy-ssh/`）
- 入口：`YuySshApp`(Application, Hilt, ProcessLifecycle 观察→切后台上锁)、`MainActivity`(FragmentActivity，门禁锁定/主界面)
- `lock/`：`PinHasher`(加盐 SHA-256)、`AppLockManager`(锁状态 + 偏好)
- `data/entity|dao|model|repo`：Room v4 —— `ConnectionEntity`、`GroupEntity`、`TagEntity`、`ProxyEntity`、`SecretEntity`(密文+IV)、`KnownHostEntity`、`SnippetEntity`、`PortForwardEntity`；`ConnectionRepository` / `SnippetRepository` / `PortForwardRepository` / `KnownHostDao`
- `data/crypto/`：`Cipher`、`KeystoreCipher`(AndroidKeystore AES-256-GCM 不可导出密钥 + 随机 IV)、`SecretsStore`（库里只存 Base64 密文+IV）
- `ssh/`：`SshConfig`(`SshSessionHandle`/`SshConnectConfig`/`SftpEntry`)、`HostKeys`(wire 解析 + SHA256 指纹)、`HostKeyVerifier`(TOFU + 变更强警告)、`JschEngine`(JSch 2.28.9；代理/多级跳板/转发/SFTP)、`Socks5Server`(动态转发)
- `session/SessionManager`：应用级会话（多标签 `SessionUi`、`runSessionLoop` 重连 3 次退避、autoStart 转发、`handleFor`/`emulatorFor`）
- `service/SessionService`：前台服务保活（`specialUse` FGS）
- `backup/`：`PassphraseCrypto`(PBKDF2-HMAC-SHA256 120k→AES-256-GCM)、`BackupCodec`(org.json)、`BackupManager`(连接/片段/已知主机/代理/端口转发)
- `sshconfig/SshConfigParser`：`ssh_config` 解析（Host/HostName/Port/User）
- `ui/`：`connections/`(列表+编辑)、`terminal/`(TerminalScreen+键盘栏+搜索)、`forwards/`、`sftp/`、`snippets/`、`screens/Settings*`、`lock/LockScreen`(PIN+指纹)、`theme/`

### 数据/安全要点
- 凭据只以密文+IV 落库；密钥在 AndroidKeystore（不可导出）；密码/口令不进日志
- 导出配置：口令派生（PBKDF2 120k）+ AES-256-GCM，走系统 SAF 文件选择器
- 应用锁：PIN = 加盐 SHA-256（不存明文）；可选指纹（BiometricPrompt）；切后台自动重新上锁
- 主机指纹：首次 TOFU 确认，变更强警告

---

## 2. 里程碑（M0–M10，均已提交且可编译 APK）

| 里程碑 | 内容 | 测试 |
|---|---|---|
| M0 | 脚手架（Compose M3 深色、导航、Hilt） | 1 |
| M1 | 连接管理（Room v1–v4、Keystore 凭据、列表/编辑） | 10 |
| M2a | 工具链升级 + JSch 引擎 + termlib 终端 + 主机指纹 TOFU | 16 |
| M2b | 多标签会话（应用级 SessionManager）、自动重连、前台服务 | — |
| M3 | 私钥/Ed25519·RSA·ECDSA、keyboard-interactive、SOCKS5/HTTP 代理、多级 ProxyJump | 22 |
| M4 | 命令片段（分类/一键发送/登录自动执行） | — |
| M5 | 端口转发 local/remote/dynamic SOCKS + 规则 + 随连接自启 | 28 |
| M6 | SFTP（浏览/上传/下载/在线编辑） | 29 |
| M7 | 应用锁（PIN+指纹）、加密导出/导入、ssh_config 导入 | 36 |
| M8 | 备份 v2（补代理+端口转发）、SAF 导出/导入 | 36 |
| M9 | 终端内搜索（只读，SelectionController） | 39 |
| M10 | termlib fork + `TerminalSearchBridge`；搜索可滚动到匹配 | 40 |

---

## 3. 测试（`./gradlew testDebugUnitTest` → 40 passed / 0 failed）

16 个测试类，含 8 个基于 **进程内 MINA SSHD** 的端到端引擎测试（无需真机）：
- `JschEngineIntegrationTest`（密码认证 / shell 回显 / 主机密钥捕获 / 拒绝）
- `AuthAndJumpIntegrationTest`（私钥认证、keyboard-interactive、多级跳板）
- `ForwardIntegrationTest`（本地转发、动态 SOCKS5 转发）
- `SftpIntegrationTest`（write→read 中文、list、mkdir、rename、delete）
- 纯逻辑：`HostKeysTest`、`KeyGenTest`、`CipherRoundTripTest`、`PinHasherTest`、`PassphraseCryptoTest`、`BackupCodecTest`、`SshConfigParserTest`、`TerminalSearchTest`(含 scrollDeltaFor)
- Robolectric DAO：`ConnectionDaoTest`、`SnippetDaoTest`、`PortForwardDaoTest`、`ScaffoldSanityTest`

---

## 4. 许可证总报告（完整见 `docs/licenses.md`）

- 运行时依赖（约 162 坐标）**全部宽松许可**：AndroidX/Compose/Hilt/Room/Kotlin/coroutines = Apache-2.0；
  `com.github.mwiede:jsch` = BSD-style；`bouncycastle:bcprov-jdk18on` = Bouncy Castle(MIT-like)；
  `org.slf4j:slf4j-api` = MIT；termlib-fork（Apache-2.0，含 libvterm = MIT）。
- **app classpath 无 copyleft**。
- 测试专用（不进 APK）：Robolectric、androidx.test、room-testing、coroutines-test、JUnit(EPL-1.0)、apache sshd-core/sftp/common(Apache-2.0)。
- termlib fork 保留原 Apache-2.0 版权头，`termlib-fork/README.md` 记录来源与 diff；`docs/licenses.md` 注明由 maven termlib 改为本地 fork。
- 审计命令：`./gradlew :app:dependencies --configuration releaseRuntimeClasspath`

---

## 5. 真机验收清单（沙箱无设备，需你亲自点检）

安装：`adb install -r app/build/outputs/apk/debug/app-debug.apk`（debug 签名）

### A. 连接与认证（5 类各连通一台）
- [ ] 密码登录
- [ ] 私钥：Ed25519 / RSA / ECDSA（各 1；支持导入与 App 内生成）
- [ ] keyboard-interactive（如服务器要求）
- [ ] IPv6 地址直连（如 `[2001:db8::1]:22`）
- [ ] NAT 非标端口（如 host:2222）
- [ ] 多级 ProxyJump 跳板机（A→B→目标）
- [ ] SOCKS5 / HTTP 代理连接

### B. 主机指纹
- [ ] 首次连接弹「确认主机指纹」（显示 SHA256、类型）→ 信任后入库
- [ ] 改服务器指纹后重连 → 「主机指纹已变更」强警告，拒绝可中止

### C. 终端
- [ ] `echo $TERM` = xterm-256color；真彩色（24bit）正常
- [ ] 中文 UTF-8 与宽字符渲染正确；复制输出为**干净纯文本**
- [ ] vim / htop / tmux 显示与按键正常
- [ ] 多标签多会话（新建/切换/关闭，全关自动返回）
- [ ] 前台服务保活（通知常驻）；断网自动重连（退避）、keepalive 防超时
- [ ] 切后台 10 分钟回来：会话未断或自动重连成功

### D. 键盘栏与手势
- [ ] Esc/Tab/Ctrl/Alt/方向/PgUp/PgDn/常用符号；Ctrl/Alt 粘滞生效
- [ ] 双指缩放字号；滑动翻历史；长按选词；双击/长按复制
- [ ] 终端内「搜索」：输入关键词 → 列出匹配 → 点一行 → **视口滚到该行**

### E. 命令片段
- [ ] 分类管理增删改；终端里「片段」一键发送；登录后自动执行

### F. 端口转发（连接编辑页 →「端口转发规则」）
- [ ] 本地 -L：本地监听 → 经 SSH 到目标（如 `ssh -L 8080:127.0.0.1:80`）
- [ ] 远程 -R：需服务器 AllowTcpForwarding
- [ ] 动态 SOCKS5：浏览器/客户端配 socks5 127.0.0.1:port 可用
- [ ] 「随连接自动启动」生效（连上即建）

### G. SFTP
- [ ] 终端顶栏「SFTP」：列目录/进入/返回
- [ ] 上传（SAF 选文件 → 写当前目录）
- [ ] 点文件在线编辑并保存回服务器
- [ ] 「下载到本地」写入 app 私有目录并提示路径

### H. 安全与备份
- [ ] 设置 PIN → 启用应用锁；冷启动/切后台回来需解锁；PIN 错有提示
- [ ] 指纹解锁（设备支持则弹 BiometricPrompt）
- [ ] 导出配置（口令）→ SAF 存文件 → 换机/清数据后导入恢复（连接+凭据+分组/标签/跳板/代理+片段+已知主机+端口转发）
- [ ] 导入 ssh_config（粘贴 Host 块 → 生成连接）

### I. 已知边界（验收时知悉）
- SFTP「下载」写 app 私有 `filesDir/downloads`（未接 SAF 导出）
- 远程转发要求服务器允许
- 搜索范围为当前保留的 scrollback + 屏幕；文本读取来自 termlib snapshot
- 第二版功能（机器状态卡/批量巡检/延迟检测/到期提醒/WebDAV 同步）按约定未做

---

## 6. 复现构建 / 校验

```bash
source ~/tools/env.sh            # JAVA_HOME=jdk21, ANDROID_HOME=sdk, PATH...
cd yuy-ssh
./gradlew assembleDebug          # → app/build/outputs/apk/debug/app-debug.apk
./gradlew testDebugUnitTest      # 40 tests, 0 failures
```
APK 指纹（M10 构建）：`63acb2891c3e125b1bf4373a3ad6ac59945033cd29a586cf3f5bf0270a111c73`（36 MB）

## 7. 维护提示
- 升级 termlib：用新 sources jar 覆盖 fork 源 + 重拷 aar 的 `res/` 与 `jniLibs/`，重放 fork diff（见 `termlib-fork/README.md`）
- AGP 9：移除 `kotlin.android`，用 `kotlin { compilerOptions }`；`compileSdk 37` 为 termlib 需要
- 每个里程碑后跑许可证审计并更新 `docs/licenses.md`
