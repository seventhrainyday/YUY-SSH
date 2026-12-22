# PocketSSH

一款 Android 原生 SSH 客户端（Kotlin + Jetpack Compose + Material 3，深色优先）。
面向需要管理多台 VPS（NAT 非标端口 / IPv6-only / DDNS / 跳板机 / 代理）的用户：
看日志、跑 htop/vim/tmux、复制终端输出。

> 独立实现：功能与交互参考 JuiceSSH，但不含任何 JuiceSSH 的闭源代码、图标、素材或商标。

## 功能（MVP）

- **连接管理**：增删改查 / 分组 / 标签 / 搜索 / 收藏 / 最近使用；字段含商家·地区·到期日·备注·登录后命令
- **认证**：密码、私钥（Ed25519 / RSA / ECDSA，App 内生成或导入）、keyboard-interactive；
  主机指纹首次确认（TOFU）+ 变更强警告；多级 ProxyJump；SOCKS5 / HTTP 代理
- **终端**：xterm-256color、真彩色、中文 UTF-8 宽字符、纯文本复制、多标签多会话、
  前台服务保活、断线重连、keepalive、终端内搜索（可滚动到匹配）
- **键盘栏**：Esc/Tab/Ctrl/Alt/方向/PgUp/PgDn/常用符号（Ctrl/Alt 粘滞）
- **命令片段**：分类、一键发送、登录自动执行
- **端口转发**：本地 / 远程 / 动态 SOCKS5，规则可保存并随连接自动启动
- **SFTP**：浏览 / 上传 / 下载 / 在线编辑文本
- **安全与备份**：PIN + 指纹应用锁（切后台自动锁）；配置加密导出/导入（PBKDF2 + AES-256-GCM）；ssh_config 导入

## 技术栈
Kotlin 2.4 · Compose Material3 · Hilt · Room · Coroutines ·
SSH 引擎 `com.github.mwiede:jsch` · 终端模拟器 `termlib`（本地 fork，见 `termlib-fork/`）· BouncyCastle

凭据仅以密文（AndroidKeystore AES-256-GCM）落库，不写日志。

## 构建
```bash
./gradlew assembleDebug        # app/build/outputs/apk/debug/app-debug.apk
./gradlew testDebugUnitTest    # 单元测试（含进程内 MINA SSHD 端到端引擎测试）
```
要求：JDK 21、Android SDK（compileSdk 37）。

## 文档
- 架构 / 许可证 / 真机验收清单：`docs/FINAL-report.md`
- 许可证审计：`docs/licenses.md`
- 各里程碑设计：`docs/M*.md`

## 许可证
第三方依赖均为宽松许可（Apache-2.0 / BSD-style / MIT 等，详见 `docs/licenses.md`）。
本仓库自身尚未声明开源许可证（可后续补充）。
