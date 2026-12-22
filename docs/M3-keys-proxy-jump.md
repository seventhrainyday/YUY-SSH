# M3 — 私钥认证 / keyboard-interactive / ProxyJump / SOCKS5·HTTP 代理

## 1. 认证（`SshAuth`）
- `Password`（已有）、**`PrivateKey(pem, passphrase)`**、**`KeyboardInteractive(password)`**、`None`
- PrivateKey：`jsch.addIdentity(name, pem.toByteArray(), null, passphrase)` → publickey 认证
- KeyboardInteractive：`session.userInfo = InteractiveUserInfo`（实现 `UserInfo`+`UIKeyboardInteractive`，把 prompt 回填密码），`PreferredAuthentications=keyboard-interactive`

## 2. 密钥生成 `KeyGen`（JSch KeyPair）
- 支持 **Ed25519 / RSA(3072) / ECDSA(P-256)**；导出 **OpenSSH v1 私钥**（可选口令）+ `ssh-…` 公钥（authorized_keys 行）
- **Conscrypt 坑修复**：Android/JVM 的 Conscrypt 提供的 EdDSA key 不是 `EdECPublicKey`，JSch 默认 JCE 实现会 ClassCastException。
  `SshCrypto.ensureProvider()` 注册 BouncyCastle 并把 JSch 配置指向 BC 实现：
  `keypairgen.eddsa` / `keypairgen_fromprivate.eddsa` / `ssh-ed25519` → `com.jcraft.jsch.bc.*`

## 3. 代理 `SshProxyConfig(ProxyKind.SOCKS5|HTTP, …)`
- 引擎：`ProxySOCKS5` / `ProxyHTTP`（含可选 user/pass），`session.setProxy(...)`

## 4. 多级 ProxyJump `SshJumpHop` 链
- `ChannelProxy(upstream)` 实现 JSch `Proxy`：在上一跳 Session 上开 `direct-tcpip` 通道，
  下一跳 Session `setProxy(该 Proxy)` → 逐跳隧道；`close()` 逆序断开全部 hop
- 每跳都用同一个 `HostKeyVerifier`（host/port 取该跳）→ 跳板机也有 TOFU/变更告警

## 5. 接线（SessionManager）
- `buildConnectConfig(connection)`：按 `authType` 取 secret 构造 `SshAuth`；`proxyId`→`SshProxyConfig`（含密码）；
  `jumpIds`→按序 `SshJumpHop`（每个跳板读它自己的连接与凭据）
- SessionManager 已处理：secret 来自 `SecretsStore`（Keystore 加密），不落日志

## 6. UI（ConnectionEditScreen / ViewModel）
- 私钥：**生成 Ed25519 / RSA / ECDSA** 按钮一键生成（私钥填入 secret 字段，**公钥弹窗**供复制到 authorized_keys）
- 新认证选项「交互」= keyboard-interactive
- **新建代理**弹窗（名称/类型 SOCKS5|HTTP/主机/端口/用户名/密码）→ 存 ProxyEntity（密码入库经 Keystore），下拉可选

## 7. 测试（`./gradlew testDebugUnitTest` → 22 passed, 0 failed）
- `KeyGenTest`（3）：Ed25519 可生成并可被 JSch 重新 load（keyType 校验）、RSA/ECDSA 生成、口令保护需 decrypt
- `AuthAndJumpIntegrationTest`（3，进程内 MINA SSHD）：
  - **私钥认证**连通并回显（Ed25519）
  - **keyboard-interactive** 认证连通
  - **ProxyJump**：jump 机 + target 两台，经 jump 的 direct-tcpip 连到 target 并回显
- 其余回归：JschEngine 3（密码/IPv6-ish/拒指纹）、HostKeys 3、加密 4、Room DAO 5、scaffold 1 全绿

## 8. 构建 / 验收
```
./gradlew assembleDebug        # BUILD SUCCESSFUL
./gradlew testDebugUnitTest    # 22 tests, 0 failures
```
APK: 38 MB, sha256 `1c1ef228…b404b63`
运行时依赖同 M2（162 坐标，全宽松许可）；新增无新 runtime 依赖（BC 已在）

## 9. 真机验收项（沙箱无法代验）
- 私钥（生成/导入）登录；keyboard-interactive 登录；多级跳板登录；SOCKS5/HTTP 代理登录
- 代理自动测试未纳入（需真实 SOCKS/HTTP 代理）；代码路径已接好，留待真机验证
- 剩余里程碑：M4 片段、M5 端口转发、M6 SFTP、M7 应用锁/加密导出/ssh_config 导入；终端内搜索
