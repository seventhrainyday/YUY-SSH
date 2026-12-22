# 阶段二（第 3 部分）— 连接编辑分段 + 分阶段「测试连接」（v1.2.2）

## 连接编辑页（`ui/connections/ConnectionEditScreen.kt` 重写）
- **三段**：基本 / 认证 / 高级（顶部 FilterChip 切换）
  - 基本：名称 / 主机 / 端口 / 用户名 / 分组 / 标签 / 收藏
  - 认证：认证方式 / 密码或私钥（私钥可生成 Ed25519/RSA/ECDSA）/ 显示隐藏
  - 高级：代理（下拉 + 新建代理）/ 跳板机（勾选生成 ProxyJump 链）/ 登录后命令 / 商家·地区·到期日·备注 / 端口转发规则入口
- **测试连接按钮**（基本页顶部）：未保存也能测，按当前表单或已保存凭据

## 分阶段诊断（`ssh/ConnectionTester.kt`）
`ConnectionTester.test(config, knownFingerprint, timeoutMs, onStep)` 逐阶段回报（`TestStep`）：
1. **DNS** — `InetAddress.getAllByName`
2. **TCP** — Socket 连接（超时、延迟 ms）
3. **SSH 握手** — `JschEngine().open` 触发密钥交换（verifier 回调即握手成功）
4. **主机指纹** — 从 verifier 拿 `HostKeyInfo`，显示 `keyType SHA256:…`；若与已记录不一致 → 标红「可能中间人攻击」
5. **认证** — 成功 / 失败（附原因）
- 任一步失败即停并显示原因；`onStep` 流式回传，UI 逐步点亮 `○/✓/✗`
- 未做：测试走真实 `JschEngine().open`（含代理/跳板）；`knownFingerprint` 参数已支持但编辑页暂未传

## 测试 / 产物
- `./gradlew testDebugUnitTest` → **71 tests, 0 failed**
  新增 `ConnectionTesterIntegrationTest`(4, MINA SSHD)：成功路径 5 步全过且顺序正确、错密码→握手/指纹 ok 认证失败、
  关闭端口→TCP 失败、无法解析→DNS 失败
- 版本 1.2.2（versionCode 7）

## 阶段二仍剩
终端页打磨（可收起顶栏 / 标签状态 / 菜单收纳 / 重连横幅倒计时 / 键盘栏两行 UI）、
左滑快捷操作、系统字体缩放、平板/横屏双栏、动效与触感。
