# 阶段四 4A — 数据安全：备份格式含 identities（v1.5.1）

> 版本号说明：现有导出已写 `version=2`（M8 加了代理/转发）。本轮把带 identities 的格式定为 **v3**；
> 解码对 v1/v2/v3 都宽容（缺字段走默认）。

## 备份格式 v3（BackupCodec）
- 新增 `BackupIdentity(name, keyType, publicKey, fingerprint, privateKey, passphrase)`
- `BackupConnection.identityName`：连接以 **identity 名称**引用密钥库
- 私钥/口令与其余 secret 一样，全部在 **口令加密信封**（PBKDF2 + AES-256-GCM）内
- `BackupData.version = 3`；v1/v2 旧备份仍可解码（缺失字段取默认/空）

## 导入（BackupManager）
- **同名 identity 冲突三选一**：`IdentityConflict.SKIP | RENAME | OVERWRITE`，**默认 SKIP（不覆盖）**
  - SKIP：沿用现有密钥，并写入 warning
  - RENAME：另存为「原名 (导入)」「(导入 2)」…，warning 提示
  - OVERWRITE：覆盖现有密钥（私钥/口令/指纹）
- **重绑**：连接按 `identityName` → 新 identity id → `setConnectionIdentity`
- **警告（不静默）**：
  - 引用的 identity 不在备份中 → 未绑定警告
  - `authType=PRIVATE_KEY` 且无 secret、也无 identity → 「无可用私钥」警告
  - 跳过/改名等提示
- **原子性**：`importEncrypted` 在 `db.withTransaction {}` 内执行；任何异常回滚；口令错误在解密阶段即失败，不产生半导入
- **导入完成页**：`ImportSummary` 新增 `identities` 与 `warnings`；设置页弹出汇总对话框
  （连接/片段/已知主机/代理/转发/密钥 数量 + 逐条警告），冲突策略用三选一选项对话框

## 测试（新增 `BackupV2IdentitiesTest`，5 项）
1. v3 往返：带 identity 的主机 → 导出 → 新库导入 → identity 重绑、私钥/口令还原、`ConnectionConfigFactory.build` 得到 `SshAuth.PrivateKey`（可认证）
2. v1 旧备份（无 identities）正常导入，无警告
3. v1 私钥连接但无 secret → 产生「无可用私钥」警告
4. 同名冲突 SKIP / RENAME / OVERWRITE 三种结果与警告
5. 口令错误 → 抛错且数据库仍为空（无半导入）

`./gradlew testDebugUnitTest` → **100 tests, 0 failed**（新增 5）
版本 1.5.1（versionCode 15）

## 已知限制
- 备份仍**不含**终端外观偏好（AppSettings：主题/字号/键盘顺序）与 snippets 收藏（仅本地）
- 冲突策略只对 identity 生效；连接/片段仍按旧行为直接新增（同名不做去重）
