# 阶段三（第 1 部分）— 已知主机管理 / 代理管理 / 应用锁增强（v1.4.0）

## 已知主机管理（工具 → 已知主机）
- 列表：`host:port · keyType`、SHA-256 指纹（等宽）、添加日期
- 删除（二次确认）→ 下次连接重新询问指纹
- 见 `ui/knownhosts/KnownHostsScreen.kt`

## 代理管理（工具 → 代理）
- 列表：名称 · 类型、host:port、用户名
- 新建（名称 / SOCKS5|HTTP / 主机 / 端口 / 用户名 / 密码→SecretsStore 加密）
- 删除（同时删密文）、**连通性测试**（`HostProbe` 2s 超时 → 显示 ms 或「不可达」）
- 见 `ui/proxies/ProxiesScreen.kt`

## 应用锁增强
- **锁定时长**：立即 / 1 分钟 / 5 分钟（`AppLockManager.lockTimeoutSeconds`）
  - 进入后台记录时间戳；回到前台时按超时判断是否上锁；进程重建也上锁
  - 不再于 onStop 无条件上锁（`onBackground()` / `onForeground()`）
- **防止截屏**：`FLAG_SECURE`（设置 → 安全 → 防止截屏）
- **切后台清空剪贴板**（`ClipboardManager.clearPrimaryClip`，API 28+）
- 设置页「安全」新增三项

## 工具页
- 已知主机 / 代理 从「阶段三占位」改为真实入口（路由 known-hosts / proxies）
- 密钥库仍为占位（下阶段）

## 测试
- `./gradlew testDebugUnitTest` → **79 tests, 0 failed**（新增 `AppLockTimeoutTest` 4 项：立即锁/超时窗口内不锁/超时后锁/未启用不锁）
- 版本 1.4.0（versionCode 10）
