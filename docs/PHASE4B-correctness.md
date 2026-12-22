# 阶段四 4B — 正确性修复（v1.5.2）

## 1. 路径感知的在线探测
- 直连主机：仍用轻量 TCP 探测（2.5s 超时）
- 有跳板/代理：走**真实路径做 SSH 握手级探测** `JschEngine.probeHandshake(config, verifier, 6s)`（经 ProxyJump/代理建 SSH 会话后断开）
- `HostStatus` 增加 `kind: ProbeKind(DIRECT/JUMP/PROXY)`；列表/详情显示方式（直连 / 经跳板 / 经代理）与检测时间；
  失败文案「不可达（经跳板）」而非一律红点
- 批量检测：`Semaphore(4)` 限并发、`probeJob.cancel()` 可取消（按钮「取消检测」）、单台超时明确

## 2. 到期提醒 → WorkManager
- `ExpiryWorker`（CoroutineWorker）+ `PeriodicWorkRequest(1 天)`，`enqueueUniquePeriodicWork(KEEP)`；WorkManager 自带开机后恢复调度
- 通知 `PendingIntent` 带 `hostId` → `MainActivity` 收 intent → `PendingNav` → 导航到 `host?id=`
- 去重不变（每主机每天一次）；新增 `ExpiryNotifier` 复用（立即检查也走它）
- 无通知权限时设置页给出明确状态与指引（去系统设置）；开启时请求权限

## 3. SFTP 上传递原子化（`JschSftpSession.upload`）
- 写唯一临时名 `.<name>.yuy-tmp-<nano>` → stat 校验大小 → rename 覆盖
- rename 不能覆盖时（OpenSSH SSH_FXP_RENAME 语义）→ 删除目标 + rename（代码注释标明风险窗口；JSch 无 posix-rename 扩展）
- 取消/失败 → 删除临时文件；覆盖前记录旧权限位，成功后 chmod 还回

## 4. 传输保活
- `TransferService`（foregroundServiceType=dataSync）：传输进行中显示进度通知 + 「取消」动作（广播 → manager.cancel）
- 队列元数据持久化（SharedPreferences JSON）；进程重启后未完成任务标记 `INTERRUPTED`「已中断，可重试」
- 任务列表提供 重试 / 取消 按钮；SAF 选择后 `takePersistableUriPermission`（读写），重试不因权限失效

## 5. 同主机多会话
- 会话 id 改为唯一实例 id（`c<connectionId>#<seq>#<n>`）；`SessionManager.openNew(connectionId)` 可开多个独立会话
- 标题带序号（(1)/(2)…）区分；各自独立重连/关闭
- 终端菜单「新会话（同主机）」；`handleFor(connectionId)` 取该连接任一已连接会话（转发/状态卡用）
- UI 说明：端口转发页注明绑定连接的一个终端会话；SFTP 用独立连接（与终端无关）

## 6. 片段「登录后自动执行」
- Room **5→6**：`snippets.autoRun`、`connections.autoRunSnippets`（默认 0）
- 仅当连接开启开关时生效；**顺序**：先发连接「登录后命令」，600ms 后按片段顺序逐条（间隔 400ms），命令与登录后命令相同则跳过
- 含 `{{变量}}` 或命中危险命令的片段禁止自动执行，片段编辑页说明原因并禁用开关
- 片段列表显示「登录后自动」标记

## 7. 测试连接补 knownFingerprint
- `ConnectionEditViewModel` 用 `KnownHostDao.findAny(host, port)` 取已存指纹传给 `ConnectionTester.test(knownFingerprint=…)`
- 不一致时诊断明确报 **HOSTKEY ✗「指纹变更：现在是…，已记录的是…」** 并停止（不再笼统失败）

## 测试（103 tests, 0 failed；较 4A 新增 3）
- `Migration5To6Test`（新增列 + 旧数据保留）
- `ConnectionTesterIntegrationTest`：`changed_known_fingerprint_reports_指纹变更`
- `SnippetUtilsTest.auto_run_eligibility`
- 既有 SFTP 集成测试适配新的大小校验
- 版本 1.5.2（versionCode 16）

## 已知限制
- posix-rename 扩展未使用：删除+rename 回退有极短窗口
- 传输队列持久化只覆盖「同进程重启」，跨设备/重装不保留
- 探测握手级会完整建 SSH 会话（含认证），对跳板/代理链路较贵；仅批量/手动触发
