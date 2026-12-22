# M5 — 端口转发（local / remote / dynamic SOCKS，规则保存 + 随连接自启）

## 1. 数据层
- `PortForwardEntity(id, connectionId(FK cascade), type=LOCAL|REMOTE|DYNAMIC, bindHost, bindPort, destHost, destPort, autoStart)`
- `ForwardType` 枚举 + Room TypeConverter
- `PortForwardDao`（按连接观察；`getAutoStart` 过滤 autoStart=1）+ `PortForwardRepository`
- AppDatabase 升到 **v4**；DI 提供 PortForwardDao

## 2. 引擎转发能力（`SshSessionHandle` 新增）
- `startLocalForward(bindHost,bindPort,destHost,destPort): Int` → `session.setPortForwardingL`（返回实际绑定端口）
- `startRemoteForward(...): Int` → `session.setPortForwardingR`
- `startDynamicForward(bindHost,bindPort): Int` → 启动本地 **SOCKS5 服务器**（`Socks5Server`），每个连接开 `direct-tcpip` 通道
- `stopLocalForward/stopRemoteForward` → `delPortForwardingL/R`
- `close()` 会关闭所有动态 SOCKS 服务器

## 3. 动态 SOCKS5（`Socks5Server`）
- CONNECT 无认证：读 greeting→回 [5,0]；读请求（IPv4/域名/IPv6 三种 ATYP）→
  `openChannel(host,port)` 在 SSH 会话上开 `direct-tcpip` 通道 → 回成功 → 双向 pipe
- 绑定端口支持传 0（系统分配），返回实际端口

## 4. 自动启动（SessionManager）
- 注入 `PortForwardRepository`；连接进入 Connected 后 `startAutoForwards(connectionId, handle)`：
  取 `autoStart=true` 的规则逐个启动（每项 try/catch，不影响主连接）

## 5. UI
- **连接编辑页 →「端口转发规则」** → `PortForwardsScreen`（按连接）
- 列表卡片（本地/远程/动态 + 是否自启）、FAB 新建、点条目编辑/删除
- 弹窗：类型(本地/远程/动态 chip)、监听地址、监听端口、目标主机/端口（动态时隐藏）、「随连接自动启动」开关
- 导航路由 `forwards?connectionId={id}`

## 6. 测试（`./gradlew testDebugUnitTest` → 28 passed, 0 failed）
- `PortForwardDaoTest`（2，Robolectric）：按连接查询 + autoStart 过滤；更新/删除
- `ForwardIntegrationTest`（2，**进程内 MINA SSHD + echo TCP 服务**）：
  - **本地转发**：`startLocalForward(...,0,...)` 返回端口 → 连本地端口 → 经 SSH 回显
  - **动态 SOCKS5**：`startDynamicForward(...,0)` → 完整 SOCKS5 握手 → 经 SSH 回显
- 其余回归全绿（引擎/认证/跳板/密钥/指纹/加密/连接/片段/脚手架）

## 7. 构建 / 验收
```
./gradlew assembleDebug        # BUILD SUCCESSFUL
./gradlew testDebugUnitTest    # 28 tests, 0 failures
```
APK: 38 MB, sha256 `866a63c2…b2a788c`
无新增运行时依赖（仍 162 坐标，全宽松许可）

## 8. 真机验收项（沙箱无法代验）
- 规则 CRUD；开启 autoStart 后连上该连接，本地/远程/动态转发生效
- 远程转发（-R）依赖服务器 AllowTcpForwarding；本地/动态直接可用
- 剩余：M6 SFTP、M7 应用锁/加密导出/ssh_config 导入；终端内搜索
