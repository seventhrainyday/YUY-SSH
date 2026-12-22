# M8 — 收尾强化（备份补齐全量 + SAF 导出/导入）

## 1. 加密备份升级到 v2（不再漏代理/转发）
- `BackupData` 新增 `proxies`、`portForwards`（`BackupProxy`、`BackupPortForward`），版本号升到 2
- `BackupCodec` 编解码新增两段 JSON
- `BackupManager`：
  - 导出：新增 proxies（含口令，来自 SecretsStore）与 portForwards（按连接名绑定）
  - 导入：**先导入 proxies**（建 ProxyEntity + 存口令，得 名→id），再建连接时按 `proxyName` 解析 proxyId；
    跳板链两遍解析不变；最后按连接名写回 portForwards（LOCAL/REMOTE/DYNAMIC + autoStart）
  - `ImportSummary` 增加 proxies / portForwards 计数
- `PortForwardDao.getAll()` / `PortForwardRepository.getAll()` 新增（供导出全量）

## 2. 走系统 SAF 的导出 / 导入
- 设置页「导出配置（加密）」→ 口令弹窗 → `CreateDocument` 选保存位置 → 写加密串
- 设置页「导入配置（加密）」→ `OpenDocument` 选文件 → 读密文 → 口令弹窗 → 导入
- 不再写死 app 私有目录，用户可选任意文档位置（云盘等）

## 3. 测试（`./gradlew testDebugUnitTest` → 36 passed, 0 failed）
- `BackupCodecTest` 扩展为 v2：含 proxies + portForwards 的 JSON 往返相等
- 其余 35 项回归全绿

## 4. 构建 / 验收
```
./gradlew assembleDebug        # BUILD SUCCESSFUL
./gradlew testDebugUnitTest    # 36 tests, 0 failures
```
APK: 42 MB, sha256 `75283e35…469e4600`

## 5. 未做（明确说明）
- **终端内搜索**：termlib 的 `TerminalEmulator` 未暴露文本快照/搜索 API（snapshot 为内部实现，仅 `getUrls()`/`getLastCommandOutput()` 可用），
  要做得深挖 termlib 无障碍 review 接口或 fork，风险高，暂缓。
- SFTP「下载」目前仍写 app 私有目录（可后续接 SAF 导出）。

## 6. 真机验收项（沙箱无法代验）
- 导出到云端/本地文件 → 换机导入后：连接(含凭据/分组/标签/跳板/代理)+片段+已知主机+端口转发 全部恢复
- SAF 选择器正常弹出并读写成功
