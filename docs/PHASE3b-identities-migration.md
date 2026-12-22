# 阶段三（第 2 部分）— 密钥库（Identities）+ Room 4→5 迁移（v1.4.1）

## 数据库迁移 4 → 5（`data/db/Migrations.kt`）
- 新增 `identities` 表 + `connections.identityId` 可空列
- **移除了 `fallbackToDestructiveMigration()`**，改为 `addMigrations(MIGRATION_4_5)` —— 老用户连接/凭据不再被清空
- 开启 Room schema 导出：`app/schemas/com.yuy.ssh.data.db.AppDatabase/{4,5}.json`
- 测试 `Migration4To5Test`（Robolectric）：用导出的 4.json 建真实 v4 库（含索引/外键）→ 插入旧连接 →
  Room + MIGRATION_4_5 打开 → 断言旧连接保留、identityId 为空、identities 可写、可绑定
- `ConnectionDao.setIdentity` / `ConnectionRepository.setConnectionIdentity`；保存连接时保留 identityId

## 密钥库（工具 → 密钥库）
- 列表：名称、`keyType · SHA256 指纹`、已绑定主机数
- **生成**：Ed25519 / RSA / ECDSA + 可选口令（`KeyGen.generate`）→ 私钥存入 SecretsStore（密文），指纹由公钥计算
- **导入**：粘贴私钥 PEM（必填）+ 公钥行（可选，ssh-ed25519 AAAA… 用于算指纹）
- **复制公钥**、**绑定多台主机**（多选 checkbox → 写入 connections.identityId）、**删除**（先解绑）
- 认证接线：`ConnectionConfigFactory` 若连接有 identityId → 用该密钥（+ 口令）作为 `SshAuth.PrivateKey`（跳板机同样适用）

## 工具页
- 密钥库 从占位改为真实入口（路由 identities）；工具页占位全部清空

## 测试 / 产物
- `./gradlew testDebugUnitTest` → **83 tests, 0 failed**（新增 `Migration4To5Test`、`IdentityKeysTest` 3 项）
- 版本 1.4.1（versionCode 11）

## 已知限制
- 加密备份暂不含 identities（已在 4A 修复：备份格式 v3 起包含 identities）
- 口令仅新建/导入时设置；修改已有口令需重新导入
- 导入时若不提供公钥行 → 指纹为空（显示「无公钥指纹」）
