# M1 — 连接管理（纯本地，不联网）

## 目标
连接配置的本地增删改查 + 分组 / 标签 / 搜索 / 收藏 / 最近使用；凭据用 Android Keystore
AES-256-GCM 加密存储，绝不明文落盘。SSH 连接本身留到 M2。

## 数据层（Room 2.6.1，version 1，exportSchema=false）
实体：
- `ConnectionEntity`（名称/主机/端口/用户名/认证方式/credentialAlias/proxyId/postLoginCommand/
  vendor/region/expireAt/groupId/isFavorite/lastUsedAt/notes/createdAt/updatedAt）
- `GroupEntity`、`TagEntity`、`ConnectionTagCrossRef`（多对多）、
  `ConnectionJumpCrossRef`（有序 ProxyJump 链）、`ProxyEntity`、`SecretEntity`（密文+IV）
- `ConnectionWithTags`（@Relation/Junction）
DAO：ConnectionDao / GroupDao / TagDao / ProxyDao / SecretDao
`ConnectionRepository.saveConnection(ConnectionInput)`：自动建分组/标签、写加密凭据、
按序写跳板链、替换标签引用；删除时级联清理凭据。

## 加密（M1 核心安全项）
- `Cipher` 接口 + `SecretEnvelope(ciphertext, iv, version)`
- `KeystoreCipher`：AndroidKeystore 里 AES-256-GCM 不可导出密钥，每次加密随机 IV
- `SecretsStore`：`put/get/delete/newAlias`，Room 只存 Base64 密文+IV，无明文、无日志

## UI（Compose + M3，深色优先）
- 连接列表：搜索框、筛选 chip（全部 / 收藏 / 各分组）、卡片（名称 user@host:port / 分组·标签·商家·地区）、
  星标开关、编辑按钮、FAB 新建
- 编辑/新建表单：名称、主机、端口、用户名、认证方式（过滤 chip）、密码/私钥（可切换显示，
  已有凭据留空不变）、分组、标签（逗号分隔）、代理下拉、跳板机多选、登录后命令、
  商家/地区/到期日/备注、收藏开关；删除（仅编辑态）

## 测试（`./gradlew testDebugUnitTest` → 10 passed）
- `CipherRoundTripTest`（4，纯 JVM）：信封往返 + 每次 IV 不同 + 篡改密文抛 AEADBadTagException +
  SecretsStore 往返且落库不含明文
- `ConnectionDaoTest`（5，Robolectric 4.14.1 真 Room 内存库）：默认值、标签经 junction 解析、
  收藏/最近使用更新、跳板链顺序、级联删除
- `ScaffoldSanityTest`（1，M0 遗留）

## 构建 / 验收
```
./gradlew assembleDebug        # BUILD SUCCESSFUL
./gradlew testDebugUnitTest    # 10 tests, 0 failures
```
APK: app/build/outputs/apk/debug/app-debug.apk（21 MB）
sha256: 765d69b01b6a95a82b515fd62b39dcd96c5550c2d6b4d01c011d67ab6aece96e

## 需你在真机确认（本沙箱无设备）
- `adb install -r app-debug.apk`
- 新建连接 → 保存 → 列表出现；搜索/分组/收藏筛选生效
- 杀进程重开，配置还在（Room 持久化）
- Keystore 加密路径（真实 AndroidKeyStore）只能在真机验证；JVM 单测覆盖的是信封/加解密逻辑
```
