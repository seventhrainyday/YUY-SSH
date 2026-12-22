# YUY-SSH

一款 Android 原生 SSH 客户端（Kotlin + Jetpack Compose + Material 3，深色优先）。
面向需要管理多台 VPS（NAT 非标端口 / IPv6-only / DDNS / 跳板机 / 代理）的用户：
看日志、跑 htop/vim/tmux、复制终端输出。

> 独立实现：功能与交互参考 JuiceSSH，但不含任何 JuiceSSH 的闭源代码、图标、素材或商标。

**版本 1.1.0**（versionCode 4）· 当前阶段：阶段一（SFTP 文件管理器）已交付

## 功能（已实测/可验证的部分）

- **连接管理**：增删改查 / 分组 / 标签 / 搜索 / 收藏 / 备注（商家·地区·到期日·登录后命令）
- **认证**：密码、私钥（Ed25519 / RSA / ECDSA，App 内生成或导入）、keyboard-interactive；
  主机指纹首次确认（TOFU）+ 变更强警告；多级 ProxyJump；SOCKS5 / HTTP 代理
- **终端**：xterm-256color、真彩色、中文 UTF-8 宽字符、纯文本复制、多标签多会话、
  前台服务保活、断线重连、keepalive、终端内搜索（可滚动到匹配）
- **键盘栏**：Esc/Tab/Ctrl/Alt/方向/PgUp/PgDn/常用符号（Ctrl/Alt 粘滞）
- **命令片段**：分类、一键发送
- **端口转发**：本地 / 远程 / 动态 SOCKS5，规则可保存并随连接自动启动
- **SFTP（1.1.0 重做）**：独立 SSH 连接进入（不必先连终端）；家目录 + 面包屑 + 路径输入；
  搜索 / 排序 / 隐藏文件 / 类型图标 / 人类可读大小 / 修改时间 / 软链接跟随；
  新建文件夹 / 新建文件 / 重命名 / 删除（确认）/ chmod / 详情 / 多选批量；
  流式上传下载 + 进度/速度/ETA/取消/重试、SAF 保存与分享、临时文件→改名、写入后 stat 校验；
  在线编辑文本（≤2MB、二进制拒开、保留换行、未保存提醒）；覆盖确认（覆盖/改名/跳过）；
  错误分类（无 SFTP 子系统 / 权限不足 / 断开 / 超时 / 磁盘满）并给中文提示
- **安全与备份**：PIN + 指纹应用锁（切后台自动锁）；配置加密导出/导入（PBKDF2 + AES-256-GCM）；ssh_config 导入

## 已知未完成（见 `docs/AUDIT-v1.0.0.md`）
- 「最近使用」未记录（touchLastUsed 未调用）
- 「登录后自动执行命令」尚未发送
- 片段「登录自动执行」未实现
- 主机详情页 / 设计系统 / 工具页 / 密钥库 / 已知主机管理 / 代理管理 / 到期提醒 / 状态卡 等在阶段二/三

## 截图
`docs/screenshots/`（Robolectric 渲染的真实 Compose 页面，**非真机**）：
`sftp-list-dark.png`、`sftp-selection-dark.png`

## 技术栈
Kotlin 2.4 · Compose Material3 · Hilt · Room · Coroutines ·
SSH 引擎 `com.github.mwiede:jsch` · 终端模拟器 `termlib`（本地 fork，见 `termlib-fork/`）· BouncyCastle

凭据仅以密文（AndroidKeystore AES-256-GCM）落库，不写日志。

## 构建
```bash
./gradlew assembleDebug        # app/build/outputs/apk/debug/app-debug.apk
./gradlew testDebugUnitTest    # 单元测试（含进程内 MINA SSHD 端到端 + Robolectric 截图）
```
要求：JDK 21、Android SDK（compileSdk 37）。
release 签名通过环境变量注入（`YUY_KEYSTORE` / `YUY_KS_PASS` / `YUY_KEY_PASS` / `YUY_KEY_ALIAS`）。

## 文档
- 阶段一（SFTP）：`docs/PHASE1-sftp.md`
- v1.0.0 审计 / 差距清单：`docs/AUDIT-v1.0.0.md`
- 架构 / 许可证 / 真机验收清单：`docs/FINAL-report.md`
- 许可证审计：`docs/licenses.md`
- 各里程碑设计：`docs/M*.md`

## 许可证
第三方依赖均为宽松许可（Apache-2.0 / BSD-style / MIT 等，详见 `docs/licenses.md`）。
本仓库自身尚未声明开源许可证（可后续补充）。
