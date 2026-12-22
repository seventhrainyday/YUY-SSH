# M7 — 应用锁 / 加密导出导入 / ssh_config 导入

## 1. 应用锁（PIN + 指纹）
- `PinHasher`：加盐 SHA-256（纯 JVM，可测）
- `AppLockManager`（@Singleton）：SharedPreferences 存 enabled/biometric/PIN 盐+哈希（不存明文 PIN）；`locked: StateFlow`
- `LockScreen`：PIN 输入 + 「指纹解锁」（`androidx.biometric` BiometricPrompt，`BiometricManager` 可用性检测）
- `MainActivity` 改为 `FragmentActivity`（BiometricPrompt 要求）；`@AndroidEntryPoint` 注入 AppLockManager；
  `locked` 为真时显示 LockScreen，否则 PocketSshApp
- `Application` 注册 `ProcessLifecycleOwner`：`onStop` → 自动 `lock()`（切后台再回来需重新解锁）
- 设置页「应用锁」：启用开关（无 PIN 时先引导设置 PIN）、设置/修改 PIN 弹窗（4–12 位，二次确认）、指纹解锁开关（设备不支持时禁用）

## 2. 加密导出 / 导入
- `PassphraseCrypto`：**PBKDF2-HMAC-SHA256(120k) → AES-256-GCM**；输出 Base64(salt|ivLen|iv|密文)（纯 JVM，可测）
- `BackupCodec`：org.json 编解码 `BackupData`（connections 含 group/tags/secret/jumps(按连接名)/favorite、snippets、knownHosts）
- `BackupManager`：`exportEncrypted(passphrase)` 汇总→JSON→加密；`importEncrypted` 解密→解析→两遍导入（先建连接、再按名称解析跳板链）
- 设置页「导出配置（加密）」写 `filesDir/pocketssh-backup.enc` 并显示路径；「导入配置（加密）」弹窗粘贴密文+口令
- 注：v1 导出覆盖 连接(+分组/标签/凭据/跳板)/片段/已知主机；**代理与端口转发规则暂不导出**（后续可加）

## 3. ssh_config 导入
- `SshConfigParser`：解析 Host / HostName / Port / User（忽略通配符 Host *、注释、其它指令；无 HostName 时用别名）
- 设置页「导入 ssh_config」：粘贴文本 → 解析 → 逐个建连接

## 4. 测试（`./gradlew testDebugUnitTest` → 36 passed, 0 failed）
- `PinHasherTest`(1)：哈希确定性/加盐相关/校验
- `PassphraseCryptoTest`(3)：UTF-8 往返、错误口令失败、每次密文不同
- `BackupCodecTest`(1, Robolectric)：BackupData JSON 往返相等
- `SshConfigParserTest`(2)：多主机/多别名/通配符忽略/默认值
- 回归：前 6 个里程碑 29 项全绿

## 5. 构建 / 验收
```
./gradlew assembleDebug        # BUILD SUCCESSFUL
./gradlew testDebugUnitTest    # 36 tests, 0 failures
```
APK: 42 MB, sha256 `753dbd92…f37df4e2`（versionName 0.2.0, targetSdk 37, compileSdk 37）
新增运行时依赖：androidx.biometric / fragment / lifecycle-process（均 Apache-2.0）

## 6. 真机验收项（沙箱无法代验）
- 启用应用锁+PIN：冷启动/切后台回来要求解锁；PIN 正确解锁、错误报错
- 指纹解锁：支持设备上弹 BiometricPrompt
- 导出→得到加密文件；在另一台/清数据后导入：连接/片段/已知主机恢复（含跳板链按名解析）
- ssh_config 粘贴导入生成连接
- 至此 **MVP 的主功能里程碑 M0–M7 全部交付**（每步可编译 APK + 单测）。
