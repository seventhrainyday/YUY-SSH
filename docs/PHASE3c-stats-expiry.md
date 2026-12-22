# 阶段三（第 3 部分）— 主机状态卡（exec 通道）+ 到期提醒（v1.4.2）

## 主机状态卡（主机详情页）
- `JschEngine.exec(config, verifier, command, timeoutMs)`：**独立 SSH 连接 + exec 通道**，返回 stdout（上限 256KB），
  不触碰终端会话；支持跳板/代理；超时自动断开
- `HostStats.COMMAND`：POSIX sh 一行命令，兼容 Debian 与 Alpine/BusyBox（`uname / /proc/uptime / loadavg / cpuinfo / meminfo / df -Pk`）
- `HostStats.parse` 解析 OS / CPU 型号 / 核数 / 负载 / 内存(总/可用) / 磁盘(总/已用) / 运行时长
- 详情页「主机状态」卡：采集按钮（采集中…）、逐项显示、失败提示；**复制 Markdown 诊断报告**
- exec 走 `ConnectionConfigFactory.build(connection)`（含 identity / proxy / jump）

## 到期提醒
- `ExpiryPolicy.shouldNotify(expireAt, now, days=7)` 纯函数；`ExpiryReminder` @Singleton：
  扫描连接 → 命中「0..7 天内到期」→ 本地通知（channel `yuy_expiry`，id=连接 id），同一主机同一天只提醒一次（SharedPreferences 记 marker）
- 设置 → 安全：「到期提醒（提前 7 天）」开关；Android 13+ 首次开启请求 `POST_NOTIFICATIONS` 权限
- 触发：应用启动时（Application.onCreate 的 IO scope）+ 打开开关时

## 测试
- `./gradlew testDebugUnitTest` → **89 tests, 0 failed**
  新增：`HostStatsTest`(3)、`ExpiryPolicyTest`(2)、`JschEngineExecIntegrationTest`(1, MINA exec 通道往返)
- 版本 1.4.2（versionCode 12）

## 已知限制
- 状态卡采集使用 `HostKeyVerifier { true }`（不复核已知主机指纹）；跳板/代理下也可用
- 到期提醒为本地通知，无后台定时（只在应用启动/开关切换时检查）
