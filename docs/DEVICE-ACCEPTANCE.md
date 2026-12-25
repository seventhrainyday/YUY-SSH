# 真机验收清单（v1.6.0）

> 说明：本清单**尚未全部跑完**。已跑过的部分写在第 6 节，其余标「待验」。
> 出问题时请用 App 内 **设置 → 导出诊断包**（脱敏：不含密码/私钥/口令）把文本发回。

## 1. 测试机器（6 类）

| # | 机器 | 说明 |
|---|---|---|
| M1 | Debian/Ubuntu + OpenSSH（默认配置） | 基线 |
| M2 | Alpine（`apk add openssh openssh-sftp-server`） | 最小系统 / BusyBox |
| M3 | NAT 非标端口（如 22022，防火墙只开放该端口） | 端口/连接 |
| M4 | IPv6-only 主机（`[2001:db8::1]`） | 地址解析 |
| M5 | 经跳板（ProxyJump，1~2 级） | 路径与探测 |
| M6 | 经代理（SOCKS5 / HTTP CONNECT） | 路径与探测 |

每类机器 × 以下检查项（共 6×6）：

| 检查项 | 期望 | 结果 |
|---|---|---|
| 终端：`vim` 打开/编辑/保存、`:wq` | 颜色/光标/滚动正常 | 待验 |
| 终端：`htop`、`tmux`（attach/new-session） | 全屏重绘正常、可交互 | 待验 |
| 中文复制：终端里选中文 → 复制 → 粘到聊天 | 复制内容完整（UTF-8） | 待验（Gboard 已验） |
| SFTP：上传/下载 200MB 大文件 | 进度/速度/ETA 正常、无损坏（sha256 一致） | 待验（小文件已验） |
| 后台 10 分钟：切后台 10 分钟后回来 | 会话仍在 / 传输未中断（前台服务通知可见） | 待验 |
| 断网重连：飞行模式 10 秒再恢复 | 自动重连（倒计时横幅）、不丢标签 | 待验 |
| 备份恢复后登录：导出→卸载→装回→导入→连接 | 认证成功（含密钥库绑定的主机） | 待验（v1.6.0 单测覆盖 v3 往返） |

## 2. 额外专项
- 二维码扫码（4C）：授权→扫导出码→导入（真机未验）
- 中文输入法：Gboard 组合输入已验；搜狗/百度/讯飞待验
- 到期提醒通知（WorkManager 每日）：授权 + 次日通知 + 点击直达详情（待验）
- 应用锁：PIN/指纹、锁定时长、防止截屏、切后台清剪贴板（待验）
- 端口转发：本地/远程/动态 SOCKS5 实测（待验）

## 3. 诊断包内容（设置 → 导出诊断包）
- 版本（versionName/versionCode）、包名
- 设备：厂商/型号、Android 版本/API、ABI、屏幕分辨率/dpi
- 语言/时区、主题/终端配色/字号
- 数据量：连接 / 片段 / 密钥 / 已知主机 / 代理 / 转发
- 最近事件（脱敏环形日志，最多 100 条；**不含密码、私钥、口令**）
通过系统分享面板发出（文本）。

## 4. 复现环境（本次用过的）
Redroid Android 13 (x86_64, 720×1280, software rendering)、Gboard 13（中文拼音）、
测试 sshd：`/opt/data/workspace/yuy_test_sshd.py`（paramiko，支持 shell + SFTP）、`adb reverse tcp:2222 tcp:2222`。

## 5. 结果记录
把每次验收的机器/日期/结论追加在此（或附诊断包）。

## 6. 已跑过的冒烟（v1.5.4–1.6.0，Redroid）
- 连接 + 终端：直输 `ls` → `ran: ls`；IME 弹出布局（见 HOTFIX-ime.md 与 `real-ime-*.png`）
- 中文：Gboard 拼音候选 → 你好 → 回车 `ran: 你好`
- SFTP：列目录（hello.txt）、上传 50B 文件（原地改名，无临时残留）
- 备份：导出加密文件（740B，SAF 保存到 Downloads）→ 导入（冲突选择 → 汇总对话框：连接1/已知主机1）
- 以上均为 **release(R8) APK** 上执行

## 7. Redroid 模拟器实测记录（v1.7.2，2026-12-23）

> 环境：Redroid Android 13 x86_64（720×1280，320dpi，软件渲染），**debug build 1.7.2 / code 31**。
> 主机地址 `127.0.0.1` 经 `adb reverse` 转到主机端口。**是模拟器，不是物理真机**；未做的一律写「未测」。

### 7.1 多输入法矩阵（终端输入一轮）

| 输入法 | 版本 | 终端 UI | 终端输入 | 结果 |
|---|---|---|---|---|
| AOSP LatinIME | 系统自带 | 10 行，提示符 + KeyboardBar 可见 | 点键盘 `ls` → `ran: ls`（服务端 `RECV b'ls'`） | 通过 `hotfix-1.7.2-latinime-terminal-input.png` |
| Gboard | 13 | 6 行 | 点键盘 `ls` → `ran: ls`（Enter 用 keyevent 66 触发） | 通过 `hotfix-1.7.2-gboard-terminal-input.png` |
| Trime | 3.3.13 | 5 行（setup + 「标准」主题后） | 点键盘 `ls` → `ran: ls` | 通过 `hotfix-1.7.2-trime-terminal-input.png` |
| 百度输入法纯净版 | 10.13.0.23 `com.baidu.input` | 3 行（ime=775px，阈值改 80% 后）；提示符 + KeyboardBar 可见 | 英文键盘点 `ls` → `ran: ls`（`RECV b'ls'`） | 通过 `hotfix-1.7.2-baidu-terminal-input.png` |
| 搜狗输入法（小米版） | 10.32.21 `com.sohu.inputmethod.sogou.xiaomi` | 8 行（ime=606px）；提示符 + KeyboardBar 可见 | 9 键拼音点按无候选（TYPE_NULL）；开「组合输入（中文）」弹模式选择后键盘不再弹出 → **输入未验证** | 键盘/布局通过，输入**未验证** `hotfix-1.7.2-sogou-keyboard.png` |
| 讯飞 | — | — | — | **未测**（未安装） |

- 百度/搜狗为 arm-only native APK（模拟器有 native bridge：`ro.product.cpu.abilist=x86_64,arm64-v8a`），可装可跑。
- **百度 IME inset = 775px = 60.5%**（比 Gboard 51% / LatinIME 42% / Trime 53% 都高）→ 之前 `>窗口 60%` 阈值会把它当无效、imeExtra=0 → 终端不空白但 KeyboardBar 被键盘挡；
  阈值改为 `>窗口 80%` 后重测：Accepted → 3 行（`47 3`），提示符 + KeyboardBar 完整可见（`hotfix-1.7.2-baidu-terminal-input.png`）。仍能过滤 Trime 未 setup 的 1232=96%。
- 搜狗首启要过两个弹窗（联网确认 → 隐私/模式选择，选「基础打字模式」）；其后 Sogou 9 键在 `inputType=TYPE_NULL` 下点按无候选，
  开「组合输入（中文）」后弹模式选择、之后 Sogou 不再弹键盘（`mIsInputViewShown=false`），切回 LatinIME/重设 IME 也没恢复 → 搜狗输入留待后续。
- 三家 IME 的 IME inset：LatinIME 542px / Gboard 656px / Trime（已 setup）676px；Trime 未 setup 时 1232px（→ 见 HOTFIX-ime.md，已修）。
- Trime 在本模拟器偶发渲染失败（logcat `GraphicBufferAllocator: Failed to allocate (4 x 4) … Unknown error -3`），与 App 无关。
- 中文组合输入：Gboard 拼音在 1.5.4 已验（`real-ime-pinyin-*.png`）；本轮只重跑了 ASCII `ls`，未重跑中文。

### 7.2 六类连接（M1–M6）

| # | 类型 | 本轮做法 | 结果 |
|---|---|---|---|
| M1 | Debian/Ubuntu + OpenSSH | Debian 13 上跑真实 `openssh-server 9.2p1`（**非 root** 运行，仅公钥认证，127.0.0.1:22022）；App 用「私钥」认证（App 内生成 Ed25519，公钥写 authorized_keys）→ 终端 `whoami` → `hermes` | 通过 `hotfix-1.7.2-acceptance-m1-openssh.png`；**非默认配置 / 非 22 端口 / 非真机** |
| M2 | Alpine + openssh | 无 Alpine 环境 | **未测** |
| M3 | NAT 非标端口 | 非标准端口 22022（adb reverse），无真实 NAT/防火墙 | 部分（同 M1，只验「非标端口」路径） |
| M4 | IPv6-only | adb reverse 只支持 IPv4 loopback，无法造 IPv6-only 可达路径 | **未测** |
| M5 | 跳板 ProxyJump（1 级） | 跳板 = 上述真实 OpenSSH(22022)；目标 = 测试 sshd(2222)；App「跳板机」勾 openssh-22022 → 终端连上 target，`ls` → `ran: ls`。服务端日志：jump sshd 新连接(34193) + target sshd 新 CONN | 通过 `hotfix-1.7.2-acceptance-m5-proxyjump.png` |
| M6 | SOCKS5 代理 | 主机起最小 SOCKS5（127.0.0.1:11080）+ adb reverse；App「新建代理 SOCKS5」→ 连接选它 → 终端连通；socks 日志 `CONNECT 127.0.0.1 2222`，target sshd 新 CONN | 通过 `hotfix-1.7.2-acceptance-m6-socks5.png`；HTTP 代理**未测** |

### 7.3 仍「未验证」（需物理真机 / 靠用户）
- 第 1 节 6×6 检查项（vim/htop/tmux 渲染、200MB SFTP、后台 10 分钟、飞行模式重连、备份恢复登录）
- 二维码摄像头扫码、到期提醒通知、应用锁、端口转发实测、大屏分屏、动态快捷方式
- 多款中文输入法（搜狗/百度/讯飞）；真机 420dpi+ 的 IME 布局与裁切复验

## 8. 终端复制增强验收（1.7.3，Redroid Android 13 720×1280）

环境：`release-smoke` 会话（`demo@127.0.0.1:2222`，经 SOCKS5 代理），LatinIME。
终端内容：`ls` → `ran: ls`；`echo https://example.com/a/b 192.168.1.20 /usr/local/bin/tool 3f2a1b9c`（含 URL/IP/路径/hash，且被终端宽度折断成两行）；`z` → 两行中文/ASCII 对齐测试输出。

| # | 检查项 | 做法 | 结果 |
|---|---|---|---|
| 1 | 长按选区 + 双端手柄 + 放大镜 | 在 `ran: echo …` 行按 0.9s | 通过 `1.7.3-longpress-handles.png`（放大镜 + 手柄 + 选区高亮 + 「选区模式」条） |
| 2 | 双击选词（URL 整段） | 在 `https://example.com/a/b` 上快速双击（两次 down/up 间隔 < 100ms） | 通过 `1.7.3-double-tap-url.png`（整个 URL 选中，非按 `/` 拆段；工具栏「Copy」+「⋮」浮在选区旁；顶部「选区模式：终端已暂停自动滚动」） |
| 2b | 三击选整行 | 同一行快速连点三下（多击窗口 600ms） | 通过 `1.7.3-triple-tap-line.png`（整行内容 `demo@yuy:~$ ls` 全选） |
| 3 | 跨屏拖选（边缘自动滚动） | 先连打 18 次 `ls` 造 scrollback → 底部行按住 0.9s 后拖到顶边并停留 2s | 通过 `1.7.3-crossscreen-drag-select.png`（选区扩到 3 行、已滚回到最早 MOTD 行；高亮跨行阶梯状；「选区模式」条在） |
| 4 | 一键复制：上一条命令输出 | 菜单 →「复制上一条命令输出」（`z` 的两行输出） | 通过 `1.7.3-copy-last-output-toast.png`（Toast「已复制上一条命令输出」）；文本见 `1.7.3-clipboard-history.png` |
| 5 | 剪贴板历史（最近 20 条，仅本地） | 菜单 →「剪贴板历史…」→ 看到刚复制的两行文本 | 通过 `1.7.3-clipboard-history.png`（「剪贴板历史（1/20）」+「复制 / 粘贴到终端 / 清空 / 关闭」） |
| 6 | 多行粘贴确认 | 剪贴板历史点「粘贴到终端」→ 弹「粘贴多行文本？即将向终端粘贴 2 行文本：…」 | 通过 `1.7.3-multiline-paste-confirm.png`；确认后文本进入终端 `1.7.3-pasted-after-confirm.png` |
| 7 | 可点元素识别 + 下划线与点按菜单 | `echo` 输出含 URL/IPv4/路径/git hash → 均自动下划线；点 URL 弹「打开链接 / 复制 / 分享」；点 IPv4/路径/hash 弹「复制 / 分享」（无「打开链接」） | 通过（见 `1.7.3-double-tap-url.png` 的下划线与 1.7.2 截图里的同款输出） |
| 7b | 多击窗口 | 双击/三击窗口取 `max(system 300ms, 600ms)`（300ms 连击太紧）；点可点元素后菜单延迟 600ms+40ms 才弹，双击仍优先选词 | 代码 |
| 8 | 选区期间暂停自动滚动 | 选区激活后终端新输出不再把选区顶走（`autoScroll` 仅 `mode == NONE` 时跑） | 代码 + 上面选区截图里的「选区模式」条证明；未单独录屏 |
| 9 | 设置开关 | 设置页：智能拼接 / 可点元素识别 / 剪贴板历史 三开关 + 「清空剪贴板历史」 | 见 SettingsScreen（未单独截图） |

未截图/未覆盖（如实记录）：Toast 之外的震动反馈未验证；「搜索选中文本」只做过编译期验证；「复制当前屏 / 复制全部 scrollback」与「复制上一条」同一 helper（单测覆盖 smartJoin / 提示符切分），未单独截图。

## 9. 桌面小部件（Glance，1.7.4）— Redroid Android 13 实测

- 安装 debug 1.7.4 后 `dumpsys appwidget` 出现 provider `com.yuy.ssh/.widget.HostsWidgetReceiver`（min 170×110dp，updatePeriod 30 分钟，widgetCategory home_screen）。
- 路径：设置 →「关于」→「添加主屏幕小部件」→ 系统「ADD TO HOME SCREEN」确认框（`1.7.4-widget-pin-dialog.png`）→ 桌面出现小部件（`1.7.4-widget-home.png`，显示 openssh-22022 / release-smoke 两台，收藏优先）。
- 点 release-smoke 一行 → 直接进入该主机终端，状态「已连接」（`1.7.4-widget-open-terminal.png`）。
- 未验证：真机桌面（不同启动器）、小部件尺寸拖拽调整、数据变更后自动刷新（`MainActivity.onStart` 调 updateAll，未单独验证）。

## 10. release 包冒烟（1.7.4，R8+shrink，x86_64，Redroid Android 13）

`assembleRelease` 成功（x86_64 10.27 MB / arm64 10.54 MB / armv7 9.68 MB / x86 9.63 MB / universal 19.48 MB）。
卸载 debug 后装 `app-x86_64-release.apk`（数据清空）：
- 启动 → 主机页空态正常（无 R8 崩溃）；`dumpsys appwidget` 见 provider `HostsWidgetReceiver`（Glance 在 R8 后保留）。
- 新建主机（名称/127.0.0.1/2222/demo/密码 x）→ 首次连接弹「确认主机指纹」→ 信任并继续 → 已连接 → `ls` → `ran: ls`（`1.7.4-release-terminal.png`）。
- 终端菜单 →「文件 (SFTP)」→ 列出 `/` 两项 hello.txt / up.txt（SFTP 在 release 可用）。
- 设置 → 导出配置（口令 test1234）→ SAF Save → 写入 `Download/yuy-ssh-backup (1).enc`（1104 B）。
- 设置 → 导入配置 → 选该文件 → 口令 → 「密钥同名冲突」选「跳过（推荐）」→「导入完成：连接 1 / 已知主机 1 / 密钥 0」（`1.7.4-release-backup-import.png`）。
- 未验证：release 桌面小部件 pin 添加（debug 已验证）、release 下二维码/端口转发等其它流程、真机。

## 11. 终端页沉浸化 + 设置密度（1.7.5，Redroid 720×1280 / 320dpi）

同机对比（1.7.4 → 1.7.5，`ssh` 服务端 `WINDOW_CHANGE` 实测）：
- 列数：**47 → 60**（默认字号 12sp → 9sp；360dp 竖屏目标 ≥60 列达成，MOTD 不再折行）。
- 行数：无键盘 22 → 36；有键盘 10 → 20（顶栏两层并一层 48dp + 终端区边距/圆角收窄）。
- 终端黑区高度占比（截图像素量）：有键盘 22.7% → 34.4%；无键盘（新增）61.9%。
- 截图：`1.7.5-before-terminal.png` / `1.7.5-after-terminal.png`；带键盘 `1.7.5-after-terminal-ime.png`；全屏 `1.7.5-fullscreen.png` / 退出后 `1.7.5-fullscreen-exit.png`。

已验：
- 顶栏一行为紧凑 48dp：返回 / 状态点·主机名 / 菜单 / 收起（多会话时点击主机名弹会话下拉 + 新会话；仅 1 会话时无下拉箭头）。
- 键盘栏单行：Ctrl/Alt/Esc/Tab/↑↓←→/片段，未截断（搜索移至菜单）；按键 36dp、上下 4dp。
- 菜单 →「全屏」：无顶栏无键盘栏，右上「退出全屏」悬浮钮可恢复（已截图）。
- 设置：滚到底最后一项距底栏约 12–16dp（无大片空白，`1.7.5-settings-bottom-light.png`）；行高 64→50dp，首屏由 5 项增到 7 项（`1.7.5-settings-top-light.png` vs `1.7.5-before-settings-top-light.png`）；浅色卡片 0.60→0.42 透明 + 22% 主色描边（不再是纯白块）；深色 `1.7.5-settings-top-dark.png` / `...-bottom-dark.png`。

未验收（如实）：
- **双指捏合调字号**只做了代码（Terminal 的 zoom 手势结束后回调 `onPinchFontSize` → `setTerminalFontSp`，与设置同源）；Redroid 上无法注入多点触控（无 /dev/input，uiautomator2 单指针），**未实测**。字号改到 9sp 的列数变化是用设置里的「字号 −」改后实测的。
- 顶边上滑退出全屏：已实现 `detectVerticalDragGestures`（22dp 顶带）但模拟器注入的拖动未触发（悬浮钮退出可用）——按「或」条款留悬浮钮为准。
- 「一屏能看到安全组完整卡片」未达成：安全组 10+ 行，50dp 行高下首屏仍只到「终端」组；仅做到「一屏多看一组」（+2 项）。


## 12. Trime 空白定位（1.8.0 收尾复查，三步）

1. **先排除 Trime 自身**（Android 系统设置 → 搜索框，不经过本 App）：
   `ime set com.osfans.trime/...` → 设置页搜索框点开 → Trime 键盘弹出（`dumpsys input_method mInputShown=true`），
   `input text wifi` → 候选条出现（我/爲/玩/問/無…），上屏正常。
   截图：`1.8.0-trime-system-settings-kb.png`、`1.8.0-trime-system-settings-typed.png`。
   **结论：Trime 自己没问题，不是环境问题** → 按第 2 步继续。
2. **App 内非 Terminal 界面**（hosts 页搜索框，用 Trime 弹键盘）：
   键盘 676px 弹出，主机列表照常显示（不空白）；`input text wifi` → 候选/上屏正常。
   截图：`1.8.0-trime-hosts-search.png`。
   **→ 不是 App 全局 insets/edge-to-edge 与 Trime 窗口的交互问题**（1.7.2 的结论复现一致）。
3. **Terminal 侧**（1.7.2 已定位修复，本轮在 1.7.5 新布局上复测）：
   旧根因 = Trime 未 setup 时 `WindowInsets.ime` 报 1232px（整窗）→ `imeExtra` 把终端挤成 1 行（空白）；
   已 setup 时 KeyboardBar 又叠 `navigationBarsPadding()` → 只剩 2 行。
   `terminalImeExtraPadding()` 忽略 > 60% 窗口高度的 ime inset；`imeExtra>0` 时 KeyboardBar 不再贴导航栏。
   **1.8.0 复测（1.7.5 新布局：48dp 顶栏 / 60 列 / 9sp）**：Trime 开终端 → 不空白，MOTD、提示符、键盘栏都在；
   `ls` → `ran: ls`（`RECV b'ls'`）。截图 `1.8.0-trime-terminal-input.png`。
   另：Trime 的 Enter 键（右下角 wiki/Enter）能回车；`input keyevent 66` 会被 Trime 吃掉不回车（输入法行为，不是 App 问题）。
   LatinIME 回归：`ls` → `ran: ls`，`1.8.0-latinime-terminal-input.png`。

## 13. 多输入法矩阵（1.8.0，四种：LatinIME / Trime / 百度 / 搜狗）

测试方式：Redroid 13 x86_64，debug 1.7.5+；`/opt/data/workspace/sshd.log` 的 `RECV` 为准，截图见 `docs/screenshots/1.8.0-*.png`。
`组合输入（中文）` 开 = 终端菜单里的「输入法先组合（拼音选词），回车提交到终端」。

| 输入法 | 拼音组词上屏 | 英文直输 | 回车 | 退格 | Ctrl+C | 切标签回来焦点 | 键盘弹出输入行可见 |
|---|---|---|---|---|---|---|---|
| LatinIME | 不适用（无拼音） | ✓ `ls`→`ran: ls` | ✓ RECV `\r` | 未单独测 | ✓ Ctrl + `c` → RECV `\x03` | ✓ 切到会话1 → `ls` 到达 | ✓ |
| Trime | ✓ 组合输入开：`ni` → 候选「你…」→ 选 → Enter → RECV `你`+`\r` | ✓ `ls`→`ran: ls` | ✓ 用 Trime 的 Enter 键 | 未单独测（组合态下 `input text` 走拼音候选，未完成该格） | 未单独测 | 未单独测 | ✓ 1.8.0-trime-terminal-input.png |
| 百度输入法 | ✓ 组合输入开 + 中/英切到「拼」九宫格：点 6→4 → 候选「你 米 呢 尼…」→ 选「你」→ Enter → RECV `你`+`\r` | ✓ `ls`→`ran: ls` | ✓ | ✓ RECV `\x7f`×2 | 未测（组合态干扰，没重测） | 未测 | ✓ |
| 搜狗输入法 | **未测**（本轮时间用尽，未动） | 未测 | 未测 | 未测 | 未测 | 未测 | 未测 |

补充现象（如实）：
- 百度 9 键（拼）在**不开**组合输入时点键没有候选（TYPE_NULL 老问题）；开「组合输入（中文）」后候选正常，选词后要按 Enter 才提交到终端（提示条文案也这么写）。
- 百度候选栏与终端快捷键栏在 y 方向重叠：第一次点候选误点了 Ctrl（Ctrl 变绿）——按候选行实际 y（约 673）点才选中。
- Trime 在不开组合输入、中文模式时，普通字母也会出拼音候选（`a a`→啊啊），不会直接进终端。
- 截图：`1.8.0-baidu-kb.png`、`1.8.0-baidu-pinyin-candidates.png`、`1.8.0-baidu-pinyin-committed.png`、`1.8.0-trime-pinyin-candidates.png`、`1.8.0-trime-pinyin-committed.png`。

## 14. 六类连接实测（1.8.0）

环境：Redroid 13 x86_64 + 宿主测试服务；adb reverse 把 127.0.0.1 的端口转进模拟器。
每类都是「连上 → 跑 `hostname` → 看输出」，截图在 `docs/screenshots/1.8.0-conn-*.png`。

| 类别 | 结果 | 证据 |
|---|---|---|
| Debian OpenSSH | ✓ | 宿主 OpenSSH（`/tmp/sshdroot9`，127.0.0.1:22022，hermes，ed25519 公钥）→ TOFU 指纹确认 → `hostname` = `28987a642e92`。`1.8.0-conn-debian-openssh.png` |
| Alpine | ✗ 未测 | 本机没有 docker/podman，没搭出 Alpine sshd（`which docker` 有 CLI 但 daemon 不可用）。环境原因，未测 |
| NAT 非标准端口 | ✓（模拟） | 用 `tcpfwd_22023.py`（22023→22022）模拟 NAT 端口映射（无真实 NAT 设备）；主机端口改 22023 → 立即重连 → `hostname` 成功。`1.8.0-conn-nat-port.png` |
| IPv6-only | ✗ 未测 | adb reverse 只支持 IPv4 loopback（无法把宿主 `::1` 的 sshd 转进模拟器）；未打通模拟器→宿主 IPv6 路由。环境原因，未测 |
| 跳板机 | ✓ | `高级 → 跳板机` 勾选 release-smoke（测试 sshd 2222）→ 立即重连 → 经跳板登到 22022 → `hostname` 成功。`1.8.0-conn-jump.png` |
| SOCKS5 代理 | ✓ | `socks5-local 127.0.0.1:11080`（tiny_socks5）；主机 高级→代理=socks5-local → 立即重连 → `hostname` 成功；`/proc/net/tcp` 见 11080 上有已建立连接（确实走了代理）。`1.8.0-conn-socks5.png` |
| HTTP 代理 | ⚠ 部分 | `http-local 127.0.0.1:11081`（自写 CONNECT 代理，本机 curl 式 CONNECT 返回 200 正常）；主机设该代理 → 立即重连 → `hostname` 成功，但 `/proc/net/tcp` **没看到 11081 上的已建立连接** → 无法证明流量走了 HTTP 代理（可能是 JSch ProxyHTTP 或「立即重连」没吃到新代理）。记为待确认。`1.8.0-conn-http-proxy.png` |

补充：`/tmp/authorized_keys` 里加了本轮新建的 app 公钥（k2）与宿主 ssh-keygen 的 yuyk2 公钥；宿主 sshd `PasswordAuthentication no`，只认公钥。


## 15. 发版前置检查（永久项，缺一不许发版）

每次发版前必须**全部**满足，任一不满足不得发版：

1. **签名校验**：5 个 ABI 的 release APK 逐个 `apksigner verify --verbose --print-certs`，
   必须 `Verifies` 且 V2 Signer 的证书 SHA-256 = `DC:F5:3B:0B:1F:56:31:4F:8C:5E:14:DC:94:A4:3D:34:C4:C0:6F:8A:8E:7D:A1:79:D0:0B:E6:5C:34:61:33:69`（release keystore，见 PROGRESS.md「签名与 keystore」）。
   **未签名 / 证书不对 → 不许发版**（1.8.0 就是反例：5 个包无签名，真机报 (33) packageInfo is null）。
2. **覆盖安装冒烟**：把 release 包在真机/模拟器上 `adb install -r` 覆盖在**同签名的上一版**上，启动一次并截图；
   确认 versionName/versionCode 递增、原有数据（主机等）仍在。
3. 发版笔记里写清 versionCode、签名指纹、已验证的 ABI。


## 16. 1.8.2 影子令牌（浅色近扁平 / 深色不变）

- `Glass.ShadowToken` + `Glass.shadowFor(shape, kind=Card|Bar|Badge)`：终端框、主机卡片/设置分组卡（GlassCard）、
  悬浮底栏/顶栏（GlassBar）、FAB、GradientBadge 全部共用同一套令牌（一次改动，全站一致）。
- 浅色（玻璃开）：`shadowCardLight` elevation 2.5dp / ambient 0.05 / spot 0.075（原 8dp / 0.16 / 0.22 → alpha ≈1/3、模糊更小、只留贴边向下的 spot）；
  `shadowBarLight` 3dp / 0.055 / 0.08；`shadowBadgeLight` 1.5dp / 0.03 / 0.045。层次靠 1dp 主色描边 + 渐变背景。
- 深色：保持原值（`shadowCardDark` 8dp / 0.16 / 0.22；`shadowBarDark` 12dp / 0.18 / 0.24；`shadowBadgeDark` 4dp / 0.10 / 0.14）。
- 「关闭玻璃效果」：`shadowOff` 1dp / 0.02 / 0.035（最轻单层投影，GlassCard/GlassBar 的 !enabled 分支也套这层）。
- 终端框（玻璃开 / 关）也加了同一个 `shadowFor`（之前终端框没有投影，只有 border）。
- 验收截图（Redroid 13 x86_64，release x86_64 1.8.2 覆盖安装）：`1.8.2-shadow-light-terminal.png`、
  `1.8.2-shadow-light-hosts.png`、`1.8.2-shadow-light-settings.png`；
  深色回归：`1.8.2-shadow-dark-terminal.png` / `-dark-hosts.png` / `-dark-settings.png`（与 1.7.5 一致，无异常）。
  目视：浅色终端框/主机卡/FAB 无一圈灰影，卡片仅 1dp 主色描边 + 极淡贴边投影。


## 17. 阶段六 6A 认证中心（1.9.0，Redroid 13 x86_64）

做了（独立提交，DB v6→v7）：
- 新增 `auth_identities`(身份) / `certificates`(证书) / `password_entries`(密码条目) 三表 + `connections.authIdentityId`（MIGRATION_6_7，存量数据不动）。
- 工具页第一张卡片「认证中心」→ 四个 Tab：身份 / 密钥 / 证书 / 密码（`ui/auth/AuthCenterScreen.kt`）。
  - 身份：名称 + 用户名 + 认证方式（密码/密钥/证书）→ 指向密码条目/密钥/证书；列表显示「被 N 台主机使用」；
    删除被引用身份时弹窗列出受影响主机名，确认后解绑并删除。
  - 密钥：列表（类型 + SHA256 指纹 + 复制公钥），新建支持 ed25519 / RSA / ECDSA（可选口令）、导入私钥（含带口令）。
  - 证书：导入 `*-cert.pub`（`ssh/SshCert.kt` 解析 key id / principals / valid_after / valid_before / SHA256），
    选择配对私钥；列表显示 principal、有效期、状态（已过期 / 即将到期 ≤7 天 / 有效）。
  - 密码：名称 + 用户名 + 密码（密文入 SecretsStore）；「查看」需应用锁 PIN（未启用应用锁则提示并允许，见注意）。
- 主机编辑页 认证 Tab：最上面「身份（认证中心，优先）」chips（不用身份 / 各身份），保留下面的单机密码/私钥兼容旧方式。
- SessionManager：连接时若 `authIdentityId` 非空 → 用户名/认证方式以身份为准（密码→密码条目、密钥→私钥、证书→配对私钥）。
- 单测 184 / 0 failed（新增 `SshCertTest` 3 例：ed25519 证书解析 / 非法输入 / 过期分组；迁移测试补 MIGRATION_6_7）。

截图：`1.9.0-6a-auth-identity.png` · `-auth-keys.png` · `-auth-certs.png` · `-host-pick-identity.png` · `-auth-identity-used.png`
（身份「id-demo」→ 密码「pw-demo」，绑定主机 upgrade-test 后显示「被 1 台主机使用」；证书 c-demo@host 显示「即将到期」）。

未做 / 待确认（如实）：
- 备份/同步包含认证数据：**未做**（BackupCodec/BackupManager 还没加这三张表）。
- 主机页「证书到期前 7 天徽标」：**未做**（目前只在认证中心证书列表显示「即将到期」）。
- 证书登录：JSch 用配对私钥登录（没有把 OpenSSH 证书发给服务器），带 CA 的服务器需后续验证/适配。
- 「连接测试能测指定身份」：未做（ConnectionTester 仍走单机字段；选了身份时测试可能不同步）。
- 私钥导出：未做（只有公钥复制；私钥永不明文导出 + 生物识别验证未实现）。
- 密码「查看」在未启用应用锁时只提示不拦截；指纹验证未接 BiometricPrompt。
- 6B（WebDAV 同步）/ 6C（mosh、Agent 转发、ssh config 导入）/ 6D（SFTP 双栏、在线编辑、小部件片段、性能对比）尚未开始。


### 6A 第二批（1.9.1 / code 39）补完
- **备份包含认证数据**（BackupCodec v4 + BackupManager）：`authIdentities` / `certificates` / `passwords`（密码明文只在加密信封里），
  连接带 `authIdentityName`；导入顺序 密码→证书→身份→连接，按 name 回填 `authIdentityId`（第二轮 jumps 重存后重新回填，避免丢绑定）。
- **主机页证书到期徽标**：ConnectionsViewModel 合并 身份+证书 流 → `certExpiryWarn`；`HostCard` 显示「证书 N 天后到期 / 证书已过期」。
  截图 `1.9.1-6a-host-cert-badge.png`（upgrade-test 绑定身份 id-cert → 显示「证书 2 天后到期」）。
- **连接测试用指定身份**：`ConnectionConfigFactory` 解析 `authIdentityId`（用户名 + 认证方式）；`ConnectionEditViewModel.testConnection`
  在选了身份时用表单 host/port + 身份构建配置（未保存也能测）。
- **私钥导出**：密钥行新增「导出私钥…」→ 需应用锁 PIN 验证 + 强制红字警告 → 才显示明文 PEM（默认不显示）；
  公钥行新增「分享公钥」（ACTION_SEND）。「导出」仅本机显示，无文件导出。
- 测试 184 / 0 failed（BackupManager 构造多了 authDao → 两个备份测试已同步）。
- 仍未做（如实）：证书真正上送 JSch（目前用配对私钥）；BiometricPrompt 指纹（只有 PIN）；密码查看在未启用应用锁时只提示不拦截；
  密钥二维码导出。


## 18. 阶段六 6B（1.10.0 / code 40）：WebDAV 同步 + 6A 三个遗留（Redroid 13 x86_64）

### 18.1 环境与设备

- **设备 A（真机 UI）**：Redroid 13 x86_64（720×1280），release x86_64 **1.10.0** 覆盖安装自 1.9.1（`adb install -r` 成功；
  原主机 upgrade-test、认证中心 6A 数据仍在 → 覆盖升级冒烟通过）。
- **WebDAV 服务器（真实，非 mock）**：本机 `wsgidav`（`pip --target /opt/data/home/webdav-py wsgidav cheroot`），
  `127.0.0.1:18081`，Basic 认证（yuy / yuy-dav-pass），目录 `/dav` → `/opt/data/home/webdav-root`；
  Redroid 通过 `adb reverse tcp:18081 tcp:18081` 访问 `http://127.0.0.1:18081/dav/yuy-ssh-sync.enc`。
  服务器校验：无认证 GET → 401，认证 PROPFIND → 207，PUT → 201。
- **设备 B 的限制（如实）**：这台 Redroid 上**无法再起第二台设备**——
  本机无 `/dev/kvm`、没装 emulator/system-image（3 核 7GB），Redroid 不允许新建用户
  （`pm create-user` → "Maximum user limit is reached"）。所以「设备 B」用两种方式验证：
  1. **Robolectric 双设备端到端测试**（`SyncManagerTest`，6 例）：两套独立 Room 库 / SharedPreferences /
     加密 base 文件 + 两个真实的 `SyncManager`/`BackupManager`/`PassphraseCrypto` 实例，打到同一个**真实 HTTP**
     （测试内 `ServerSocket` 最小 WebDAV：GET/PUT + Basic Auth）→ 覆盖 双向同步 / 删除不复活 / 冲突三选一 /
     保留两份恢复 / 本地覆盖 / 离线补同步 / 未配置。
  2. **脚本模拟设备 B**（`/opt/data/home/sync_probe.py`，复用同一套 PBKDF2+AES-GCM 格式，直接 PUT 到 wsgidav）：
     在 Redroid 真机 UI 上产生「远端被另一台改过」的场景（拉取、冲突、并发加主机）。
- **证书认证实测服务器（真实 OpenSSH）**：本机无 sshd 二进制 → 用 apt 下载解包（非 root）Debian bookworm
  `openssh-server 9.2p1` 到 `/opt/data/home/aptssh/root9`，用 `LD_LIBRARY_PATH` 指定解包出来的 libwrap 后以当前用户运行：
  `127.0.0.1:22024`，`AuthorizedKeysFile none` + `TrustedUserCAKeys /tmp/yuy-ca-test/ca.pub`
  （**只接受 CA 签发的证书，裸公钥/密码全部拒绝**）。
  CA：`/tmp/yuy-ca-test/ca`，用户密钥 `id_user`，证书 `id_user-cert.pub`（principal=hermes，`ssh-keygen -s ca -I yuy-test -n hermes -V +1d`）。
  `ssh -i id_user`（带 cert）→ `CERT_OK / hermes`；`ssh -i id_user -o CertificateFile=none` → `Permission denied (publickey)`。
  Redroid：`adb reverse tcp:22024 tcp:22024`。
- **注意**：本轮 Redroid 被另一台设备/另一个操作者并发占用（NekoBox、WebView 反复被 `am start` 拉到前台，
  `uiautomator dump` 多次报 "UiAutomationService already registered"）。所有点击都加了「当前前台是 com.yuy.ssh 才点」的保护，
  未对其它 App 做任何操作；个别步骤因此重试了几次，截图均为最终状态。

### 18.2 6A 三个遗留

| 项 | 实现 | 实测证据 |
|---|---|---|
| 证书真正上送 JSch | `SshAuth.PrivateKey` 新增 `cert`；`JschEngine` 把证书行作为 `addIdentity(name, pem, cert, pass)` 的 pub 参数；`SessionManager` / `ConnectionConfigFactory` 的 CERT 身份解析同时取配对私钥 + 证书行。mwiede/jsch 2.28.9 自带 `OpenSshCertificateAwareIdentityFile` / `OpenSshCertificateParser`（jar 内确认，UserAuthPublicKey 会发送证书 blob），**不需要**换引擎或自写 userauth。 | ① JVM + 真实 OpenSSH：`CertAuthRealSshdTest`（2 例）：带证书 → 连接成功并执行命令输出 `CERT_JSH_OK`/`hermes`；不带证书 → 认证失败（夹具缺省时 `Assume` 跳过）。② **Redroid App 内**：备份导入一个 CERT 身份（`id-cert-real`→证书 `cert-user`→私钥 `cert-key`）+ 主机 `cert-real`（127.0.0.1:22024）→ 主机详情→终端→TOFU 指纹（`SHA256:6myE+…`，与 `ssh-keygen -lf hostkey.pub` 一致）→登录后 `whoami` = `hermes`、`echo cert_in_app_ok` 回显成功。截图 `1.10.0-6b-cert-auth-terminal.png`。 |
| BiometricPrompt 指纹（私钥导出/密码查看） | 新增 `ui/lock/SensitiveGateDialog.kt`：设备有指纹 → 打开即弹 `BiometricPrompt`（`promptBiometric` 支持自定义标题，失败可切 PIN）；无指纹有 PIN → PIN 输入；都没有 → **直接拒绝**（只给「取消」）。`RevealPasswordDialog` / `ExportPrivateKeyDialog` 都先过这道门；未启用应用锁也不再放行。 | Redroid 无指纹硬件（`pm list features` 无 fingerprint）且未设 PIN：查看密码 → 弹「未设置应用锁 PIN，且此设备未录入指纹，无法验证…」仅「取消」，密码不显示（`1.10.0-6b-password-gate-blocked.png`）；导出私钥同理（`1.10.0-6b-export-key-gate-blocked.png`）。**指纹弹窗本身未在真机验证**（无指纹设备）；PIN 分支代码与旧版一致。 |
| 密钥公钥二维码导出 | 认证中心→密钥：新增 QR 图标 → `PubkeyQrDialog`（QrCode.bitmap 220dp + 指纹 + 公钥文本 + 复制；仅公钥，不含私钥/口令）。 | Redroid：k-demo → 二维码弹窗正常显示（`1.10.0-6b-pubkey-qr.png`）。 |

### 18.3 6B 同步本体（真机 + 服务器）

实现：`sync/SyncModel.kt`（载荷/规范 JSON/三路合并+墓碑）、`sync/SyncManager.kt`（WebDAV GET/PUT、加密、冲突三选一、
冲突副本、状态 StateFlow）、`sync/SyncScheduler.kt`（启动 / 改动防抖 4.5s / 联网恢复 / 回前台触发）、
`BackupManager.applySyncSnapshot`（清空同步范围表 → 全量重建，清孤立密文）、`ui/sync/SyncScreen.kt`、主机页状态条、设置入口。

真机操作流水（Redroid，release 1.10.0，截图在 `docs/screenshots/1.10.0-6b-*`）：

| 步骤 | 结果 | 截图 |
|---|---|---|
| 设置→数据→同步（WebDAV）填 URL/用户名/密码/同步密码→保存并同步 | 状态「已同步 · 已上传（首次同步）」；服务器文件 3308 B Base64 密文 | `-settings-sync-row.png`、`-sync-screen.png`、`-sync-uploaded.png` |
| 服务器文件检查（原始字节） | `grep upgrade-test/demo@127/pw-demo/k-demo/id-demo` 命中 0；`sync_probe.py dump` 用同步密码可解出完整数据（connections 1 / identities 1 / authIdentities 2 / certificates 1 / passwords 1 / knownHosts 1 + settings）；错误口令解不开 | 终端输出（见下） |
| 主机页 | 顶部状态条「同步 · 已同步 · 19:33」，点状态条直达同步页 | `-hosts-sync-status.png` |
| 新增主机 sync-a（10.9.9.1）→ 等自动同步（未手动点） | 约 9 秒后状态条变「已同步 · 19:34」；服务器载荷 syncVersion=2 且含 sync-a | `-hosts-autosynced`（未单独留图，见 hosts-pulled） |
| 脚本模拟设备 B 改 sync-a→10.9.9.2（syncVersion=3）→ 真机点「立即同步」 | 「已拉取远程更新」；主机页显示 root@10.9.9.2:22 | `-hosts-pulled.png`、`-sync-pulled` |
| **冲突**：关闭自动同步 → 真机把 sync-a 改 10.9.9.3（本地）→ 脚本把 sync-a 改 10.9.9.4（远程 v4）→ 立即同步 | 弹「同步冲突（1 项）· 主机「sync-a」· 两边都修改」，三选一，**两边都没被覆盖**（本地仍 10.9.9.3，服务器仍 10.9.9.4） | `-conflict-dialog.png` |
| 选「保留两份」 | 「冲突：本地副本已另存（conflict-20261223-193719-local.enc），已采用远程版本」；本机变 10.9.9.4；副本文件在 app 私有目录且为密文（`grep sync-a/10.9.9.3` 命中 0，3680 B）；同步页列出「本地冲突副本（1）… 恢复」 | `-conflict-keep-both.png`、`-conflict-copy-list.png` |
| 点「恢复」副本 | 确认框→「已恢复本地副本 …（下次同步将上传）」；主机页「同步 · 已同步 · 有改动待上传」、sync-a 回到 10.9.9.3 | `-copy-restored.png` |
| 点「立即同步」 | 「已上传本地改动」；服务器 syncVersion=5、sync-a=10.9.9.3 | `-sync-uploaded`（同流程） |
| 删除 sync-a → 立即同步 | 服务器载荷 syncVersion=6，无 sync-a，`tombstones: [{kind: connection, key: sync-a, at: …}]`；主机页共 1 台 | `-hosts-deleted.png`、`-sync-after-delete.png` |
| 脚本模拟设备 B（已合并过墓碑）新增 sync-b → 真机同步 | 「已拉取远程更新」；主机页 sync-b + upgrade-test，**sync-a 没有被复活**，墓碑仍在 | `-hosts-after-b-add.png` |
| 断网（停 wsgidav）→ 新增主机 offline-h | 不弹错不打扰；主机页「同步 · 离线 · 待补同步 · 下次联网自动补同步」 | `-hosts-offline.png` |
| 重启 wsgidav → 切后台再回前台（启动触发） | 自动补同步成功：「已同步 · 19:42」，服务器 syncVersion=8 含 offline-h、墓碑仍在 | `-hosts-offline-recovered.png` |

**删除不被另一台复活（两台设备语义）**：由 `SyncManagerTest.delete_on_one_device_is_not_resurrected_by_the_other` 验证——
A/B 同步 h1+h2 → A 删 h1 上传（载荷含墓碑）→ B 同步后 h1 也被删 → B 加 h3 上传 → A 同步仍无 h1。
另有 `stale_device_with_other_edit_does_not_resurrect_deleted_host`（B 离线改了别的主机，A 删了 h1 → 合并后 h1 仍删、B 的改动保留、无冲突）。

**端到端加密**：`PassphraseCrypto`（PBKDF2-HMAC-SHA256 120k + AES-256-GCM）沿用备份格式；同步载荷 =
`SyncPayload`（data + tombstones + syncVersion + deviceId + updatedAt）。本机 base 快照与冲突副本也都用同步密码加密存文件（私有目录）。

**同步内容**：`BackupData` 全部字段——主机（含分组/标签/收藏/跳板/代理/身份绑定）、身份、密钥（私钥+口令）、证书、
密码条目、片段、已知主机、代理、端口转发、设置（主题/终端配色/字号/键盘/玻璃等 12 项；字段级三路合并，两边改同一字段以本地为准，不弹冲突）。

### 18.4 单测与发版前置

- 单测 **204 / 0 failed**（上一轮 184；新增 18 `sync.*`：SyncMergeTest 12 + SyncManagerTest 6；新增 2 `CertAuthRealSshdTest`）。
- 发版前置（§15）：5 个 release APK（arm64-v8a / armeabi-v7a / x86 / x86_64 / universal）
  `apksigner verify --verbose --print-certs` 全部 `Verifies`，V2 证书 SHA-256 = `DC:F5:3B:0B:1F:56:31:4F:8C:5E:14:DC:94:A4:3D:34:C4:C0:6F:8A:8E:7D:A1:79:D0:0B:E6:5C:34:61:33:69`。
- 覆盖安装：Redroid 上 1.9.1（code 39）→ `adb install -r app-x86_64-release.apk`（1.10.0 / code 40）成功，原有主机与认证中心数据保留。


## 19. 阶段六 6C（1.11.0 / code 41）：SSH Agent 转发 + ssh_config 导入增强（mosh 未做）

### 19.1 环境

- Redroid 13 x86_64，release x86_64 **1.11.0**（从 1.10.0 `adb install -r` 覆盖，数据保留：5 台主机 + 同步配置 + 认证中心）。
- **真实 OpenSSH（纯公钥，供 Agent 转发测试）**：`/tmp/yuy-ca-test/sshd_config25`，`127.0.0.1:22025`，
  `AuthorizedKeysFile /tmp/yuy-ca-test/id_user.pub`、`PasswordAuthentication no`、`AllowAgentForwarding yes`（bookworm 9.2p1，见 §18.1 的解包方式）。
  Redroid `adb reverse tcp:22025 tcp:22025`。
- 对照：同机 22024 为「只认 CA 证书」的 sshd（§18.1）。
- Redroid 上本机还开着其它操作者使用的 App，点击前均确认前台是 com.yuy.ssh（与 §18 相同的保护）。

### 19.2 SSH Agent 转发（ForwardAgent）

实现：`connections.agentForwarding`（DB v8 / `MIGRATION_7_8`，默认 0）→ `ConnectionInput`/Repository/`BackupCodec`（备份+同步）→
`ConnectionEditScreen` 高级 Tab 开关（带安全提示）→ `SshConnectConfig.agentForwarding` → `JschEngine.open`：
`jsch.configRepository = OpenSSHConfig.parse("Host *\n  ForwardAgent yes\n")`，打开 shell 通道时 JSch 发 `auth-agent-req@openssh.com`，
`ChannelAgentForwarding` 用本会话 `identityRepository` 里已加载的密钥响应签名。

> 踩坑记录：`session.setConfig("ForwardAgent", "yes")` **不生效**——JSch 在 `Session.applyConfigChannel()` 里读的是 **JSch 级** `ConfigRepository`，
> 不是会话 config；必须 `jsch.setConfigRepository(OpenSSHConfig.parse(...))`。第一版这样写导致 App 内嵌套 ssh 仍然 Permission denied，改为 JSch 级后通过。

验证：
- **JVM + 真实 OpenSSH**：`AgentForwardRealSshdTest`（2 例，夹具缺省时 Assume 跳过）：
  开转发 → 远端登录后嵌套 `ssh -o BatchMode=yes -p 22025 hermes@127.0.0.1 "printf 'AGENT%s' _NESTED_OK"` 输出 `AGENT_NESTED_OK`；
  关转发 → 同样命令 `Permission denied (publickey)`。
- **Redroid App 内**：主机 `agent-real`（127.0.0.1:22025，身份 `id-agent`=KEY→`agent-key`→`id_user` 私钥；`agentForwarding=true` 由备份导入/编辑页开关保存）。
  主机详情 → 终端 → TOFU（`SHA256:6myE+…` 与 hostkey.pub 一致）→ 输入同一嵌套 ssh 命令 → 输出 `AGENT_DEVICE_OK`。
  截图：`1.11.0-6c-agent-switch.png`（高级 Tab 开关 ON）、`1.11.0-6c-agent-forwarding-terminal.png`（嵌套 ssh 成功）。
  对照：同一主机在 1.10.0（无该字段/未开启）上执行同一命令得到 `Permission denied (publickey)`（当时截图已被成功图覆盖，结论以 JVM 负例测试为准）。
- 备份/同步：`AgentForwardingBackupTest`（快照含字段、克隆连接复制开关、加密备份→导入后仍为 true）；Redroid 服务器密文解出 `agent-real.agentForwarding=true`。

### 19.3 ssh_config 导入增强

实现：`SshConfigParser` 支持 `Host *` 等纯通配符块作为后续主机的默认值（具体值优先）、`IdentityFile`、`ProxyJump`（含 `user@host:port` 与逗号多跳）、
`Match` 块忽略、重复 Host 只取第一个；`SshConfigImport.plan(...)`（纯函数）：同名连接 → 更新（不重复创建）、IdentityFile 文件名与已有密钥同名 → 绑定、
ProxyJump 逐跳按「连接名或 host」匹配（含本次一起导入的主机）、缺失项出警告；`ConnectionRepository.setJumpChain` 只替换跳板链。
`SettingsViewModel.importSshConfig` 输出「已导入 N 台（新建 x / 已存在 y），绑定密钥 a，绑定跳板 b」+ 逐条警告。

- 单测：`SshConfigParserTest` 2 → 8 例（默认值继承与覆盖、ProxyJump/IdentityFile/Match、ProxyJump none、重复 Host、plan 绑定与警告）。
- **Redroid 实测**：设置 → 数据 → 导入 ssh_config，粘贴
  ```
  Host *
    User ops
  Host cfg-bastion
    HostName 10.5.5.1
    Port 2200
  Host cfg-app
    HostName 10.5.5.2
    IdentityFile ~/.ssh/cert-key
    ProxyJump cfg-bastion
  ```
  导入后设置页底部提示：`已导入 2 台（新建 2 / 已存在 0），绑定密钥 1，绑定跳板 1`（`1.11.0-6c-sshconfig-imported.png`）；
  主机页搜索 cfg：`cfg-app ops@10.5.5.2:22`、`cfg-bastion ops@10.5.5.1:2200`（User 继承自 `Host *`，`1.11.0-6c-sshconfig-hosts.png`）；
  同步密文解出：`cfg-app jumps=['cfg-bastion'] identityName='cert-key'`、`cfg-bastion port=2200 user=ops`、`agent-real agentForwarding=true`（syncVersion 14）。

### 19.4 mosh：调研结论（本轮未实现）

- mosh 客户端 `mosh-client` 是 C++ 原生程序（依赖 protobuf、OpenSSL、ncurses/tinfo、utempter 等，用真实 pty 做终端状态同步 SSP，走 UDP+OCB）。
  仅做「SSH 启动 `mosh-server` 拿 MOSH CONNECT」没有客户端毫无意义；纯 Kotlin 重写 SSP/OCB/终端状态机风险与工作量过大。
- 本机 `$ANDROID_HOME/ndk` 不存在（只有 build-tools/cmdline-tools/platform-tools/platforms），交叉编译 Termux 版 mosh-client 还要打包其运行时库并做 pty 桥接；本轮不做。
- 远端 mosh-server 不是障碍（Debian 有 mosh 包，apt 可查到）。后续若要做：装 NDK → 交叉编译 mosh-client（或引入 Termux 预编译包 + libs）→ 在 App 内建 pty → 把 SSH 引导出的 UDP 端口和 key 喂给它。已写入 README 限制。

### 19.5 单测与发版前置

- 单测 **214 / 0 failed**（1.10.0 为 204；新增 10：`AgentForwardRealSshdTest` 2、`Migration7To8Test` 1、`SshConfigParserTest` +6、`AgentForwardingBackupTest` 1）。
  期间 `ForwardIntegrationTest.dynamic_socks5_forward_relays_through_ssh` 在全量跑时超时 1 次，单独重跑 2/0 通过（负载抖动，记录在此）。
- 发版前置（§15）：最终 5 个 release APK `apksigner verify` 全部通过，V2 证书 SHA-256 = `DC:F5:3B:0B:1F:56:31:4F:8C:5E:14:DC:94:A4:3D:34:C4:C0:6F:8A:8E:7D:A1:79:D0:0B:E6:5C:34:61:33:69`；
  Redroid 1.10.0（code 40）→ `adb install -r` 1.11.0（code 41）成功，原有 5 台主机 / 同步配置 / 认证中心数据保留。
- 首次 1.11.0 构建在 App 内验证时发现「保存后自动同步无变化」→ 根因：`BackupManager.buildBackupData()` 漏传 `agentForwarding`（快照不含该字段，合并时本地=base）。
  修复后重建（20:43 的 release 包）并补 `AgentForwardingBackupTest`，上述 Redroid 结果均为修复后重建包的实测。


## 20. 阶段六 6D（1.12.0 / code 42）：SFTP 双栏 + 小部件片段 + 性能对比（在线编辑为既有功能，复验）

### 20.1 SFTP 双栏（同一连接两个目录，左右互传）

实现：`SftpViewModel` 增加第二栏状态 `SftpPane`（path/entries/selection/loading）与 `dual`/`busy`；
单栏会 → 菜单「双栏模式（左右互传）」→ 两栏初始同目录；每栏路径行（↑ / 路径尾部 / 刷新）+ 勾选（复选框或长按）→ 出现「复制→」「移动→」，
把选中**文件**经现有 SFTP 会话 `download`→`upload` 到另一栏当前目录（上传后 `stat` 校验字节数；目标同名自动改名 `name (1).ext`；目录跳过并提示）；
移动 = 复制成功再删源；完成后两栏一起刷新，提示「已复制 N 个文件 → /dir（跳过 M 个目录）」。UI：`SftpDualContent`/`DualPane`（`ui/sftp/SftpScreen.kt`），窄列深路径只显示尾部（`shortPath`）。
说明：「本地 ↔ 远程」双栏需要 SAF 树/全盘存储权限，本轮没做；这里的两栏都是同一台服务器上的远端目录（用作远端目录间整理/搬文件）。

- 单测：`SftpShortPathTest` 1 例；`SftpScreenshotTest.sftp_dual_pane_dark`（Robolectric 渲染截图 `docs/screenshots/sftp-dual-dark.png`）。
- **Redroid 实测**（release 1.12.0；主机 `agent-real` → 文件（SFTP），真实 OpenSSH 9.2 22025，已为该 sshd 加 `Subsystem sftp`）：
  - 单栏用搜索进 `/opt/data/zdual-src`（fs1.txt, fs2.txt）→ 菜单「双栏模式（左右互传）」→ 两栏都是 zdual-src；
    右栏 `↑` 到 `/opt/data`、在右栏滚动找到 `zdual-dst` 点进去（空目录）。
  - 左栏勾 fs1.txt → 「复制→」→ 提示 `已复制 1 个文件 → /opt/data/zdual-dst`，右栏立即出现 fs1.txt（`1.12.0-6d-dual-copy.png`）；
    宿主机 `ls`：zdual-dst/fs1.txt 24B ✓，zdual-src/fs1.txt 仍在 ✓。
  - 左栏勾 fs2.txt → 「移动→」→ 提示 `已移动 1 个文件 → /opt/data/zdual-dst`，右栏出现 fs2.txt、左栏不再有 fs2.txt（`1.12.0-6d-dual-move.png`）；
    宿主机 `ls`：zdual-dst 有 fs1.txt+fs2.txt，zdual-src 只剩 fs1.txt ✓。

### 20.2 在线编辑（既有功能，本轮复验）

`SftpScreen` 长按/点文件 → `EditorDialog`（≤2MB、二进制拒开、保留换行、未保存提醒、保存 `upload` 回远端）。
本轮复验：双栏里点左栏 fs1.txt 可打开编辑器（没改代码）；单测/截图沿用 1.1.0 以来既有项。

### 20.3 小部件片段

实现：`HostsWidget.kt` 增加「片段 · 点击复制」区（收藏片段优先，没有收藏取前 3 条：`pickWidgetSnippets`；受 `LocalSize` 高度控制条数）；
点击 → `WidgetCopyActivity`（透明、无界面、exported=false）写剪贴板 + Toast「已复制片段：<标题>」→ 立刻 finish（Android 10+ 广播接收器不能写剪贴板，必须走前台 Activity）；
`SnippetsViewModel` 保存/删除/改收藏后调用 `HostsWidgetUpdater.refresh` 刷新小部件；`SnippetDao.getAll()` 新增。
- 单测：`WidgetSnippetTest` 2 例（收藏优先/回退前 3 条/截断；透明 Activity 写入剪贴板并 finish）。
- Redroid：创建片段 `disk-usage` / 命令 `uptime`（60 个片段 0→1 ✓，见 20.3 备注）；**小部件在 Redroid 桌面放置未成功**：
  设置→关于→「添加主屏幕小部件」在 1.12.0 上没弹系统确认框（`requestPinAppWidget` 未生效；5D 时同设备成功过，本轮 Launcher3 在并发操作下也没能通过长按→小部件→拖拽放上去），
  所以「小部件里显示片段并点击复制」的**桌面真实呈现未验证**，只有上述 Robolectric 行为测试。已记入 README 限制。

### 20.4 性能对比

见 `docs/PHASE6D-perf.md`（`PerfBenchmarkTest`，`PERF|` 行）。摘要：PBKDF2 加/解密 64KB ≈119/118 ms（同步主要成本）；三路合并 300 主机 7 ms；
BackupCodec 300 主机 1/2 ms；SFTP 过滤排序 5000 项 2 ms；真实 sshd `/usr/bin` 485 项列目录 42 ms；1MB 上传/下载各 4 ms（loopback）。
未与 JuiceSSH/Termius 对比（无闭源 APK、无物理真机，不编数据）。

### 20.5 单测与发版前置

- 单测 **220 / 0 failed**（1.11.0 214；新增 6：`PerfBenchmarkTest` 2、`SftpScreenshotTest` 双栏 1、`SftpShortPathTest` 1、`WidgetSnippetTest` 2）。
  说明：`ForwardIntegrationTest.dynamic_socks5_forward_relays_through_ssh` 在全量跑时仍偶发 `Read timed out`（MINA sshd 进程内转发，负载高时；单跑 `--rerun-tasks` 2/2 通过；`soTimeout` 已从 5s 放宽到 15s）。
- 发版前置（§15）：最终 5 个 release APK `apksigner verify` 通过，V2 证书 SHA-256 同 §19；Redroid 1.11.0 (41) → 1.12.0 (42) `adb install -r` 覆盖成功，数据保留（7 台主机 / 同步配置 / 认证中心 / 1 条片段）。
- Redroid 冷启动（release 1.12.0，`am force-stop` 后 `am start -W`，两次）：`TotalTime` = **1662 ms / 1750 ms**（软件渲染，仅记录，无历史基线可比）。
- 最终 1.12.0（21:39 构建，含 `shortPath`）装机后复验：主机 7 台 / 同步状态保留；`agent-real` → 文件（SFTP）→ 双栏 → 复制新建的 `zdual-src/fs3.txt` → 提示 `已复制 1 个文件 → /opt/data/zdual-dst`，
  两栏路径显示 `…/data/zdual-src`、`…/data/zdual-dst`，宿主机 `ls` 见 zdual-dst/fs3.txt 22B ✓（`1.12.0-6d-dual-final.png`）。


## 21. 阶段六 6D 补完（1.12.1 / code 43）：双栏本地栏（SAF）+ 语法高亮 + 小部件片段动作 + v1.12.1 发布

### 21.1 SFTP 双栏的本地栏（SAF 目录，本地 ↔ 远端，复用传输队列）

实现：
- `ui/sftp/LocalBrowser.kt`：只用 `DocumentsContract`（树 URI + 文档 URI）：列子项（目录在前、名称不分大小写排序）、`rootDocUri`、`displayName`、`createDocument`、`delete`。不需要全盘存储权限。
- `SftpViewModel`：`LocalPane`（treeUri/dirUri/dirName/entries/selection/loading/error）、`localMode`；`setLocalTree`（根文档 URI + 目录栈）、`localNavigate/localUp/localRefresh/localToggleSelect/localSelectAll/localClearSelection`；
  `transferLocalToRemote(move)`：对每个选中**文件**（目录跳过并计数）在远端当前目录按 `SftpFormat.uniqueName` 改名后 `transferManager.enqueueUpload(connectionId, dest, localUri, onFinished)`；移动 = 上传 DONE 后 `LocalBrowser.delete` 本机文档；
  `transferRemoteToLocal(move)`：在 SAF 当前目录 `createDocument`（同名先 uniqueName）后 `enqueueDownload(..., onFinished)`；移动 = 下载 DONE 后删远端文件。
- `SftpTransferManager`：`enqueueUpload/enqueueDownload` 增加可选 `onFinished: (TransferState) -> Unit`（任务终态回调，异常吞掉）；任务仍持久化（回调不持久化）。
- UI：`SftpDualContent` 右栏「本机」/「远端」切换；`LocalDualPane`（本机目录列表、复选框、复制→/移动→）；localMode 下左栏按钮变「复制到本机→」「移动到本机→」；顶部 `TransferBar` + 任务对话框复用（进度/取消/重试）。
- 单测：`LocalBrowserTest` 4 例（假 DocumentsProvider：根 URI/displayName、排序、子目录/不存在、uniqueName 规则）；`SftpScreenshotTest` 增 `sftp_dual_pane_with_local_pane_dark`（`sftp-dual-local-dark.png`）。

Redroid 实测（1.12.1；主机 `agent-real` → 文件(SFTP) → 双栏；本机目录 `/sdcard/Download/ylocal`（l1.txt, l2.txt, sub），远端 `/opt/data/zremote`（app.yaml, r1.txt, r2.txt）；SAF 选择器：Download → ylocal → USE THIS FOLDER → ALLOW）：
- 本机 → 远端 **复制** l1.txt：提示 `已加入上传队列 1 个文件 → /opt/data/zremote`，传输条 `↑ l1.txt 完成`；宿主机 zremote/l1.txt 10B，本机 l1.txt 仍在（`1.12.1-local-copy.png`）。
- 本机 → 远端 **移动** l2.txt：提示 `已加入移动队列 1 个文件（上传后删本机） → /opt/data/zremote`；宿主机有 l2.txt，设备 `/sdcard/Download/ylocal` 里 l2.txt 已删（`1.12.1-local-move.png`）。
- 远端 → 本机 **复制** r1.txt：提示 `已加入下载队列 1 个文件 → 本机 ylocal`，设备 r1.txt 内容 `remote-one`，远端 r1.txt 仍在（`1.12.1-remote-to-local.png`）。
- 远端 → 本机 **移动** r2.txt：提示 `已加入移动队列 1 个文件（下载后删远端） → 本机 ylocal`；设备有 r2.txt，宿主机 zremote/r2.txt 已删（`1.12.1-remote-move.png`）。
- **同名规则**：本机 l1.txt 再复制到远端（远端已有 l1.txt）→ 远端出现 `l1 (1).txt`，原 l1.txt 不动（`1.12.1-local-clash.png`）。
- 说明：本地栏的走查在 23:04 构建的 1.12.1 上完成；23:11 最终构建只改了 `widget/HostsWidget.kt`（sizeMode/行数）与 `hosts_widget_info.xml`，本地栏代码未变。
  SAF 授权是持久的，但双栏的「本机目录」选择不跨页面保存（重新进 SFTP 需再点一次「本机」并选目录）。

### 21.2 在线编辑语法高亮（shell / yaml / json / conf，纯词法）

实现：`ui/sftp/CodeHighlight.kt`（`langFor` 按扩展名：sh/bash/zsh、yml/yaml、json、conf/cfg/ini/properties/service/env/toml；`spans(text, lang)` 返回 KEYWORD/KEY/STRING/COMMENT/NUMBER 区间；
`isTooLarge` >500×1024 字符）；`CodeHighlightUi.kt`（`HighlightTransformation : VisualTransformation`，`OffsetMapping.Identity`）；`EditorDialog` 顶部「语法高亮 · <语言>」+ 开关，
大文件显示「语法高亮已关闭（大文件 > 500KB）」且不显示开关；未知扩展名不显示该行。不做语义分析/LSP。
单测：`CodeHighlightTest` 8 例（语言识别、500KB 边界、shell 关键字/字符串/注释/数字/变量、yaml 键/列表/行内注释、json 键 vs 值、conf 段/键/注释）+ `HighlightTransformationTest` 2 例（YAML span 颜色与恒等映射、JSON 键/值不同色）。
Redroid：SFTP 打开 `/opt/data/zremote/app.yaml` → 标题 `app.yaml`、`语法高亮 · YAML` + 开关「开」；键 `name:`/`port:`/`enabled:`/`hosts:` 与 `true` 为主色（薄荷绿）、`yuy-demo`/`alpha`/`beta`/`22` 为次色（浅蓝）、`# comment` 灰斜体（`1.12.1-yaml-highlight.png`）。配色取自当前主题，因此本主题下数字与字符串同色、布尔与键同色（同属 keyword 类）。

### 21.3 小部件片段动作：复制 / 执行到指定主机 + 桌面放置验证

实现：
- `HostsWidget.kt`：片段行右侧「复制」（青）与「执行」（橙）；`runSnippetIntent` → `WidgetRunActivity`；片段区标题「片段 · 复制 / 执行到主机」；行数由 `widgetRowCounts(heightDp, hasSnippets)` 决定。
- `WidgetRunActivity`（非导出、Compose）：Android 13+ 先请求 `POST_NOTIFICATIONS`（拒绝也继续）；列出最近 6 台主机；选中后用 `ConnectionConfigFactory.build` + `JschEngine().exec(config, HostKeyVerifier { true }, command, timeoutMs = 15s, maxBytes = 64KB)`（与主机状态卡同一一次性 exec 通道）；成功/失败都调 `SnippetResultNotifier.notifyResult`（channel `yuy_snippet_result`「片段执行结果」，标题「片段已执行/执行失败：<标题>」+ 主机 + 输出摘要 BigText），并 Toast。含 `{{占位符}}` 或危险命令的片段不执行，页面提示到 App 内发送。
- `SnippetResultNotifier`（`notify/SnippetResultNotifier.kt`）。

**之前「不弹确认框」的真实原因（更正 §20.3 的说法）**：logcat 显示 `START act=android.content.pm.action.CONFIRM_PIN_APPWIDGET cmp=com.android.launcher3/.dragndrop.AddItemActivity` 其实已经启动；
是自动化脚本的 dump 助手每次都会 `am start com.yuy.ssh/.MainActivity` 把 App 拉回前台，把 launcher 的确认框顶掉了。改用不拉前台的 uiautomator dump 后，「添加主屏幕小部件」→ 确认框（3×2 预览 + ADD TO HOME SCREEN）→ 桌面出现小部件。
**Glance 两个坑（已修）**：
1. `Column` 容器最多 10 个子元素（日志 `Truncated Column container from 11 to 10`：5 主机 + 3 片段 + 标题/空行/片段标题 = 11）→ 片段区被截掉。改为按高度限行（有片段时 hostRows+snippetRows ≤ 5），`WidgetSnippetTest.widget_row_counts_stay_within_glance_column_limit_of_10_children` 守住。
2. `SizeMode.Responsive` 的候选列表里没有 3×2（≈242×219dp）这一档，Glance 退回 170×110dp → 高度判断把片段裁掉；改 `SizeMode.Exact`。`hosts_widget_info.xml` 的 `targetCellHeight` 2→3（新放置的默认更高）。

单测：`WidgetSnippetTest` 5 例（片段选取、复制 Activity 写剪贴板并 finish、成功/失败通知标题与正文、行数 ≤10 约束）。
Redroid 实测（1.12.1 23:11 构建）：
- 桌面 3×2 小部件：`YUY-SSH` / `agent-real hermes@127.0.0.1:22025` / `片段 · 复制 / 执行到主机` / `disk-usage`（命令 `uptime`）+ `复制` `执行`（`1.12.1-widget-home.png`）。
- 点「执行」→ 通知权限弹窗（Allow YUY-SSH to send you notifications?）→ ALLOW → `执行片段：disk-usage / uptime / 选择要执行的主机`（agent-real、cert-real、cfg-app、cfg-bastion、offline-h、sync-b，`1.12.1-widget-run-picker.png`）→ 选 agent-real →
  5 秒后 Activity 结束，通知栏：`片段已执行：disk-usage` / `agent-real` / `23:14:28 up 2 days, 14:37,  0 users,  load average: 0.84, 2.11, 2.28`（真实 OpenSSH 22025 的输出，`1.12.1-widget-run-notification.png`）。
- 点「复制」→ Toast `已复制片段：disk-usage` + Android 13 剪贴板浮层显示 `uptime`（`1.12.1-widget-copy-toast.png`）。

### 21.4 单测与发版前置（v1.12.1）

- 单测 **238 / 0 failed**（1.12.0 为 220；新增 18：`CodeHighlightTest` 8、`HighlightTransformationTest` 2、`LocalBrowserTest` 4、`SftpScreenshotTest` 本地栏 1、`WidgetSnippetTest` +3（通知 2 + 行数 1））。
  全量跑时 `ForwardIntegrationTest.dynamic_socks5_forward_relays_through_ssh` 仍偶发 `Read timed out`（负载相关；单跑 `--rerun-tasks` 通过，本次全量为 0 失败）。
- 发版前置（§15）：5 个 release APK（23:11 构建）`apksigner verify` 通过，V2 证书 SHA-256 同 §19；Redroid 1.12.0 (42) → 1.12.1 (43) `adb install -r` 覆盖成功，数据保留（7 台主机 / 1 条片段 / 同步配置 / SAF 授权）。


## 22. 1.13.0（code 44）：延迟探测修正 + 拖拽排序 + 检查更新 + 长按菜单/文本选择 + 键盘栏重做

### 22.1 在线延迟探测修正（SSH banner 握手、中位数、方式标注）

根因（先查后改）：
- 旧实现直连主机只测 `Socket.connect`（纯 TCP connect），不含 SSH banner；手机开 VPN/TUN（如 Clash TUN）时 SYN 会被本机代理立即应答，测到的是「到本机代理」的 2–5 ms，不是链路延迟。
- 现在直连 = `HostProbe.probeSshBanner`：DNS 解析（记录 IP）→ **TCP 连接 + 读到第一行 `SSH-...` banner 的总耗时**；读不到 banner 直接判失败（本地代理只接 TCP、不回 SSH banner，骗不过）；跳板/代理 = 走实际路径的 `JschEngine.probeHandshake`（经跳板/代理的完整握手）。各 3 次取中位数；<1 ms 视为异常不显示数字（标「—」+ 原因）；每次探测写 logcat（tag `HostProbe`：host:port、方式、解析地址、原始采样、中位数、原因）。
- 显示：卡片延迟旁小字「方式 · HH:mm」（直连/经跳板/经代理），>10 分钟变灰；无有效值显示「—」，详情页给「已过期（>10 分钟）」与原因。
- 单测：`HostProbeTest` 7 例（含中位数、空/`<1ms` 拒绝、真实 banner 计时、只接 TCP 不回 banner 的监听被判失败）、`ProbeDisplayTest` 3 例（`—` 规则、方式+时间、10 分钟过期）。

Redroid 实测（release 1.13.0，00:06 构建）：
- `agent-real` 127.0.0.1:22025（直连，真实 OpenSSH）：`HostProbe: probe host=127.0.0.1:22025 kind=直连 addr=127.0.0.1 samples=[26, 27, 33] median=27 reason=null`；详情页显示 `在线 · 直连 · 27ms` / `检测于 00:16`（`1.13.0-probe-loopback.png`）。
- `gh-ssh` github.com:22（新建主机，直连）：`HostProbe: probe host=github.com:22 kind=直连 addr=172.134.120.129 samples=[155, 171, 166] median=166 reason=null`；卡片 `166ms` / `直连 · 00:17`（`1.13.0-probe-remote.png`）。
- 对照（同一台远程机、电脑侧计时）：本机容器 Python `socket.create_connection(github.com:22)` + 读 banner 3 次 `[155.5, 131.9, 134.5] ms` 中位数 **134.5 ms**；Redroid `ping github.com` 平均 71.6 ms。App 测得的 166 ms 与电脑侧 134 ms 同一量级（几十到几百 ms），不再出现 2–5 ms。
- 局限：跳板/代理路径的探测（JSch 握手）只有单测/代码路径，没有在 Redroid 上单独造跳板对照；可用目标只有 loopback 与 github.com。

### 22.2 服务器与分组拖拽排序（随同步/备份传播）

实现：
- DB v9：`MIGRATION_8_9` 给 `connections` 加 `sortOrder`（groups.sortOrder 已有）；`ConnectionDao.setSortOrder/setSortOrderAndGroup`、`GroupDao.setSortOrder`、`ConnectionRepository.applyManualOrder/applySortOrders/applyGroupOrder`。
- 排序：`HostSort.MANUAL`（按 sortOrder 再名称；手动模式不再收藏置顶），拖拽开始 `beginDrag()` 若当前不是手动则把当前显示顺序固化为 sortOrder 并自动切到「手动」；`dragHost(id, ±1)`/`dragGroup(id, ±1)` 用纯函数 `ManualOrder` 步进（同组换位、跨组插入相邻主机前/后、组顺序交换）；`endDrag()`。
- UI：`HostCard`/`GroupHeader` 长按拖拽（`detectDragGesturesAfterLongPress`，64dp 步进阈值，`HapticFeedbackType.LongPress` 起始 + `TextHandleMove` 每步）；`Modifier.animateItem()` 占位动画；**长按后不移动直接松手仍打开原来的长按菜单**；「手动」排序 chip。
- 同步/备份：`BackupConnection.sortOrder` + `BackupGroup(name, sortOrder)`（`BackupData.groups`）；`SyncKinds.GROUP`；`SyncMerge` 对主机/分组的「只差 sortOrder」冲突 → 不弹冲突，按同步版本**后写胜出取远程**（真实字段改动/一删一改仍走原冲突与墓碑规则，删除不复活不变）；`BackupManager` 导入回填分组 sortOrder。
- 单测：`ManualOrderTest` 6 例（同组、跨组上下、边界、组换位、未分组 null-key 回归）、`SyncMergeTest` +4（order-only 取远程、单边顺序传播、顺序+真实改动仍冲突、分组顺序同步）、`OrderBackupTest` 2（往返/旧备份默认 0）、`Migration8To9Test` 1。
- **踩坑**：`ManualOrder.moveHost` 第一版写 `hosts.entries.firstOrNull { dragId in it.value }?.key ?: return null`，未分组主机的 key 就是 null → 被当成「找不到」，Redroid 上拖拽完全不动；改成 `firstOrNull ?: return null` 并加回归测试。

Redroid 实测：
- 长按拖 `cert-real` 下一格：DB `sortOrder` 从 `agent-real 0 / cert-real 1` 变为 `cert-real 0 / agent-real 1`（`1.13.0-drag-before.png` / `1.13.0-drag-after.png`；拖拽过程触觉反馈在设备上能感到，截图看不到）。
- 先点「最近」再拖 `agent-real` 下一格 → 自动切到「手动」，DB `cert-real 0 / agent-real 1`，界面顺序 `cert-real, agent-real, cfg-app…`。
- 同步：防抖自动同步后 `syncVersion 22`，wsgidav 上的密文解出 `cert-real 0, agent-real 1, cfg-app 2, cfg-bastion 3, gh-ssh 4, offline-h 5, sync-b 6, upgrade-test 7`（顺序随同步上传）。
- 「另一台设备顺序一致」：本机无第二台设备，由 `SyncMergeTest` 的 order-only/单边传播用例 + 服务器载荷的 sortOrder 一致性验证；没有第二台设备的截图。
- 局限：跨组拖入/拖出与分组标题拖拽只有纯函数单测（Redroid 上现有主机均未分组，没走真实分组拖拽）。

### 22.3 检查更新

实现：`update/UpdateChecker.kt`（GitHub `releases/latest`，8s 超时，UA；解析 tag/body/assets；`versionCode` 优先读 notes 里的 `versionCode N`，没有则 versionName 语义比较；**只提示更高版本，禁止提示降级**；按 `Build.SUPPORTED_ABIS` 选 `app-<abi>-release.apk`，兜底 universal；notes 摘要去 Markdown/截 320 字；下载到 `cache/updates/` 先写 `.part`，**写入字节数必须等于资产 size 且 >0**，否则删除并报「大小校验失败…不安装半成品」）；
设置→关于：「检查更新」行、「启动时静默检查更新」开关（默认开，`AppSettings.updateCheckOnStart`）、新版本面板（版本号 + APK 大小/文件名 + 摘要 + 进度 + 下载并安装）；`MainActivity.onStart` 进程内一次静默检查，有新版才 Toast。安装：`REQUEST_INSTALL_PACKAGES` + 未授权时跳系统「安装未知应用」页 + `FileProvider(cache/updates)` + `ACTION_VIEW`（package-archive）。
构建参数 `-PfakeVersionCode/-PfakeVersionName` 只用于模拟旧版测试包。
单测：`UpdateCheckerTest` 6 例（解析、仅升不降/相同不提示、无 versionCode 退化比较、ABI 选择、摘要、本地 HTTP 下载大小一致成功/不一致失败并删 `.part`/size=0 拒绝）。

Redroid 实测：
- 当前版 1.13.0（44）：设置→检查更新 → `当前已是最新（1.13.0 ≥ 1.12.1）`（v1.12.1 notes 无 versionCode → 名称比较；`1.13.0-update-latest.png`）。
- 模拟旧版：`-PfakeVersionCode=40 -PfakeVersionName=1.11.0` 同签名包 `adb install -r -d` → 设置→检查更新 → `新版本 1.12.1 · APK 10.0 MB（app-x86_64-release.apk）` + 摘要 + 「下载并安装」（`1.13.0-update-found.png`）→ 点下载：cache 里 `app-x86_64-release.apk` = **10470441 字节**（与 Release 资产一致）→ 提示「请先允许安装未知应用」并跳到系统 `ManageAppExternalSourcesActivity` → 打开 Allow → 返回再点 → 系统安装器 `YUY-SSH / Do you want to update this app?`（`1.13.0-update-installer.png`）→ UPDATE → 装成 **1.12.1 / 43** → 再 `adb install -r` 覆盖回 1.13.0 / 44。
- 局限：设备上验证的是「notes 无 versionCode → 名称比较」路径；`versionCode` 解析路径由单测覆盖（下个 release 的 notes 写入 `versionCode N` 后走数值比较）。

### 22.4 长按复制菜单 + 文本选择

实现：termlib-fork `Terminal` 新增 `onLongPressMenu: ((Offset) -> Unit)?`——提供时长按只弹菜单（不再进入字符选区），**双击选词 / 三击整行 / 选区手柄不变**；`TerminalScreen` 长按菜单 7 项：复制（从屏幕）/ 复制（整个会话）… / 粘贴 / 保存副本… / 分享副本 / 保持屏幕常亮：开|关 / 清除；「复制（整个会话）」打开 `SessionTextDialog`（AndroidView `TextView` `setTextIsSelectable(true)` + ScrollView，系统选择手柄，底部「取消 / 全选 / 复制所选」；有选区复制选区，无选区复制全文；文本由既有 `TerminalCopyTools.smartJoin(lineTexts, cols, smartJoin)` 生成——折行拼接与 ANSI 剥离规则与现有复制一致）；粘贴复用 `pasteIntoTeminal`（多行确认）；保存副本走 `CreateDocument("text/plain")`；分享副本写 `cache/share/yuy-session-*.txt` + FileProvider + `ACTION_SEND`；清除 = `clearScrollback()` + `clearScreen()`（VM `clearTerminal`）。

Redroid 实测：长按终端 → `终端操作` 菜单 7 项（`1.13.0-longpress-menu.png`）；复制（整个会话）→ `选择文本（整个会话）` 页显示从 Debian banner 到 `$` 的整段会话文本（`1.13.0-select-page.png`）；全选 → 复制所选 → 对话框关闭回终端（`1.13.0-select-all.png`）。
局限：保存副本/分享副本/粘贴/清除/保持屏幕常亮未逐项截图（保存/分享走系统选择器，代码路径同既有导出）；文本选择页的拖拽手柄本身未单独截图。

### 22.6 单测与发版前置（1.13.0）

- 单测 **269 例**：全量跑 268 通过，1 例失败为 `ForwardIntegrationTest.dynamic_socks5_forward_relays_through_ssh` 偶发 `Read timed out`（负载相关，单跑 `--rerun-tasks` 2/0 通过，历史已知）。
  本轮新增 31 例：`HostProbeTest` +4、`ProbeDisplayTest` 3、`ManualOrderTest` 6、`SyncMergeTest` +4、`OrderBackupTest` 2、`Migration8To9Test` 1、`UpdateCheckerTest` 6、`TerminalKeysTest` 4、`KeyboardSettingsTest` 1。
- 发版前置：5 个 release APK（00:43 最终构建）`apksigner verify` 通过，V2 证书 SHA-256 同 §19；Redroid 1.12.1(43) → 1.13.0(44) `adb install -r` 覆盖成功、数据保留；冷启动 `am start -W` TotalTime ≈1850ms（软件渲染）。

### 22.5 键盘栏重做（默认两行大键 + 自定义）

实现：`TerminalKeys`（ROW1：命令/ESC/TAB/↑/HOME/END；ROW2：CTRL/CTRL+C/←/↓/→/输入；EXTRA_CATALOG：ALT、PgUp、PgDn、`|`、`~`、`/`、`-`、`_`、`:`、`*`、F1–F12；`singleRowKeys` 单行模式）；`KeyboardBar` 重写：两行 44dp 高、`weight(1f)` 均分、间距 4dp、无横向滚动、标签 ≥5 字符用 10sp 其余 12sp；附加键显示在顶部一行（可横滚）；「命令」→ 片段面板、「输入」→ `toggleIme()`（IME 显隐）、CTRL 粘滞沿用 `ctrlArmed`、CTRL+C 直接发 `\u0003`；`BarKeyButton` 触觉反馈 + 点亮态。设置→终端：「键盘栏两行（大键，默认）」开关（默认改 true）、「自定义键盘栏按键」对话框（已选列表 ↑/↓/移除 + 可添加候选 + 恢复默认）、「恢复默认键盘栏」；`AppSettings.resetKeyboardDefaults()`。
单测：`TerminalKeysTest` 4 例（两行默认布局与序列、候选目录含 F1–F12 序列、normalize/extras 保序去重、单行布局）、`KeyboardSettingsTest` 1 例（默认两行 + reset）、原 `TerminalKeyOrderTest` 3 例仍通过。

Redroid 实测：设置→恢复默认键盘栏 → 终端：附加键行（ALT/PgUp/F1）+ 两行大键（命令 ESC TAB ↑ HOME END / CTRL CTRL+C ← ↓ → 输入），**系统键盘弹出时键盘栏完整在键盘上方**（`1.13.0-kb-two-rows.png`）；自定义对话框加 ALT/PgUp/F1 并保存（`1.13.0-kb-custom-dialog.png`、`1.13.0-kb-settings.png`）；终端里 `sleep` 后点 CTRL+C → 输出 `^C` 回到 `$`（`1.13.0-ctrlc.png`）；点 CTRL 点亮粘滞态（`1.13.0-ctrl-armed.png`）。
局限：粘滞 CTRL + 字母组合只验证了点亮态与 CTRL+C 直达，未用软键盘逐键验证 Ctrl+字母；「输入」按钮的显隐切换在设备上确认了 IME 在栏上方正常（开关按钮本身未单独截图）。


## 23. 1.13.1（code 45）：三件真机反馈修复（文本选择换行 / 键盘栏默认双行 / 长按选区回归）

### 23.1 文本选择页换行丢失（P0）

根因（实测确认）：`TerminalCopyTools.joinWrappedLines` 用**原始行长**（`cur.length >= cols`，行字符串被空格补齐到 cols，所以每行都「长度 == cols」）判定折行 → 除最后一行外全部被拼成一段；空行（trim 后为空）也被并入。另：`TerminalSearchBridge` 没有暴露每行 `softWrapped` 标志，且本机 JNI 层实测 `softWrapped` **全为 false**（logcat `YuyJoin flags=000…`），不能只信标志。

修复（严格规则，三处共用 `smartJoin`）：
- `joinWrappedLines(lines, cols, wraps?)`：先 `stripAnsi` + `trimEnd` 再判断。
  - `wraps` 与行数一致且**至少有一个 true** 时以 `wraps[i]` 为权威（true 才拼接；false 即硬换行）；
  - 否则（包括全 false = 标志不可用）退回列宽启发式：`trim 后长度 >= cols`（最后一列有非空字符）且该行不是提示符行，且下一行非空且不是提示符行，才拼接；
  - 空行、短行（含用空格补满 cols 的短行）、提示符行一律保留换行。
- `TerminalSearchBridge.lineWraps(): List<Boolean>`（默认空实现）+ Terminal 快照实现；`TerminalScreen` 的复制当前屏 / 复制整个 scrollback / 会话文本 / 选区（`SelectionManager.getSelectedText` 原本就按 `softWrapped` 处理）共用同一规则；`Terminal.kt` 内置复制菜单同样传 flags。
- 单测：`CopyToolsTest` +7（新增 5 例：MOTD 样例含空行+折行+短行+提示符、补空格短行不拼、提示符满宽不拼、flags 真折行拼接、flags=true 遇空行不吞空行；全 false flags 回落启发式 2 例）；共 32 例。

Redroid 实测（1.13.1，60 列终端）：在终端打印 `Welcome to Alpine!` + 空行 + 200+ 字符段落 + 空行 + `setup-alpine` + `AFTER_MARKER`，长按选区 → 工具栏「菜单 ▾」→「复制（整个会话）」，选择文本页文本：
```
The programs included with the Debian GNU/Linux system are free software;
the exact distribution terms for each program are described
in the
individual files in /usr/share/doc/*/copyright.

Debian GNU/Linux comes with ABSOLUTELY NO WARRANTY, to the extent
permitted by applicable law.
$ echo V2VsY29tZSB0byBB... (整条折行的 base64 命令合并成一行) ... | base64 -d; echo AFTER_MARKER
Welcome to Alpine!

The Alpine Wiki contains a lot of information about how to set up Alpine Linux including networking, package management, user accounts and services. Read the documentation before you continue.

setup-alpine
AFTER_MARKER
$
```
即：真折行（顶满 60 列、末列非空）合并；`described` / `extent` 行末为空格（末列为空）不合并，按「仅末列非空才拼」规则保留换行；空行与提示符行完整保留。截图 `1.13.1-select-page-fixed.png`、终端现场 `1.13.1-motd-terminal.png`。
局限：`softWrapped` 由 JNI 提供但目前全 false，所以走的是列宽启发式（与用户规则一致）；「硬换行恰好落满列宽」的极端输出会被误拼（概率极低）。

### 23.2 键盘栏默认双行

- 默认值已是双行（`AppSettings` `K_KB2` 默认 `true`，仅 `setKeyboardTwoRows` 时写入；老用户手动关过则保留其 `false`）。
- 「没改过」升级用户不写盘 → 保持默认双行；单行按钮加 `widthIn(min = 40.dp)`。
- 新增单测：`KeyboardSettingsTest.existing_user_who_chose_single_row_keeps_the_choice`（预置 `keyboard_two_rows=false` → false 保留）；默认双行用例已在 1.13.0 加。
- Redroid 实测：
  - 全新状态（`pm clear com.yuy.ssh` 后）：设置页「键盘栏两行（大键，默认）」「自定义键盘栏按键：默认（无附加键）」（`1.13.1-fresh-settings-kb.png`）；重建一台密钥认证主机（`alpine-key` 127.0.0.1:22025）打开终端 → 默认就是两行大键 **命令 ESC TAB ↑ HOME END / CTRL CTRL+C ← ↓ → 输入**，无附加键行（`1.13.1-fresh-terminal.png`）。
  - 关闭「键盘栏两行」→ 终端单行栏：dump 每个按键的点击盒（父节点 bounds）：命令/CTRL/ESC/TAB/←/↓/↑/→ **全部 88px = 44.0dp ≥ 40dp**（320dpi，1dp=2px），截图 `1.13.1-single-row-terminal.png`。
- 说明：为验证全新安装执行了 `pm clear`，清空后 AndroidKeyStore 密钥被系统删除，恢复的 `pm clear` 前数据备份里的密文无法解密（launch 时 `AEADBadTagException` 崩溃）——这是「移除密钥后恢复旧数据库」的既有边界（非本次改动），已如实记录，未在本次修改。

### 23.3 长按选区回归修复

- termlib `Terminal` 移除 `onLongPressMenu` 拦截：长按始终进入 `GestureType.Selection`（`selectionManager.startSelection` + `showMagnifier = true` + `onAutoScroll`/`startAutoScroll` 边缘自动滚动）；双击选词（`SelectionMode.WORD`）/三击选行（`SelectionMode.LINE`）路径保留。
- `SelectionController` 新增 `selectedText()`（不写剪贴板、不清选区），供工具栏"复制/分享"取文；`SelectionManager.getSelectedText` 本身按 `softWrapped` 处理折行，与复制规则一致。
- `TerminalScreen`：选区出现时显示工具栏 **复制 / 全选 / 分享 / 菜单 ▾ / ✕**（`SelectionToolbarModel` 纯模型），「菜单」展开：`复制（整个会话）` / `粘贴` / `保存副本…` / `保持屏幕常亮：开|关` / `清除`；原「长按直接弹 7 项菜单」已删除。
- 回归测试：`LongPressSelectionRegressionTest` 5 例（工具栏 4 键 + 菜单 5 项；`Terminal.kt` 源码契约：无 `onLongPressMenu`、长按块含 `Selection` + `startSelection` + `showMagnifier=true` + `startAutoScroll/onAutoScroll`；双击/三击路径仍在；`TerminalScreen` 无 `longPressMenu` 状态/对话框且用 `SelectionToolbarModel`；四类复制路径都传 `lineWraps()`）。另 `CopyToolsTest` 32 例。
- Redroid 实测（`alpine-key` 终端，60×11）：
  - 长按约 0.9s 出现放大镜（`1.13.1-lp-magnifier.png`）；
  - 按住拖向顶部边缘：选区高亮扩展、视图自动滚动、出现白色手柄（`1.13.1-lp-crossscreen.png`）；
  - 松手后顶部出现绿色选区工具栏：复制 / 全选 / 分享 / 菜单 ▾ / ✕，文本保持高亮、手柄可见（`1.13.1-lp-toolbar.png`）；
  - 点「菜单 ▾」展开：复制（整个会话）/ 粘贴 / 保存副本… / 保持屏幕常亮：开 / 清除（`1.13.1-lp-menu.png`）；
  - 点「复制（整个会话）」→ 选择文本页（见 23.1）。
- 局限：工具栏的「粘贴/保存副本/保持常亮/清除/分享」按钮代码路径与 1.13.0 相同，本轮未逐个截图；「复制选区」按钮未单独截图（文字内容已由选择文本页验证）。

### 23.4 单测与发版前置（1.13.1）
- 单测 **282 例全部通过**（1.13.0 为 269 例；本轮 +13：`CopyToolsTest` +7、`LongPressSelectionRegressionTest` 5、`KeyboardSettingsTest` +1）。其中 1.13.0 已知偶发的 `ForwardIntegrationTest.dynamic_socks5_forward_relays_through_ssh` 本轮全量通过。
- 发版前置：5 个 release APK（01:30 构建，versionCode 45 / versionName 1.13.1）`apksigner verify` 通过，证书 SHA-256 `dcf53b0b…13369` 同 §19；Redroid `adb install -r` 覆盖安装成功（1.13.0(44) → 1.13.1(45)）。


## 24. 1.13.2（code 46）：恢复「复制整个会话（选择文本）」入口 + 命名统一

改动：
- 终端 ⋮ 菜单（`TerminalScreen`）：`复制当前屏` / **`复制全部会话`**（原「复制全部 scrollback」，直接复制）/ **`复制整个会话（选择文本）`**（紧跟其后，打开原 `SessionTextDialog`：整个 scrollback 可选文本 + 系统手柄 + 底部 取消/全选/复制所选）/ `复制上一条命令输出`。toast 改为「已复制全部会话」。
- 选区工具栏「菜单 ▾」：`复制整个会话（选择文本）` / `复制全部会话` / `粘贴` / `保存副本…` / `保持屏幕常亮：开|关` / `清除`（`SelectionToolbarModel.menuActions` 同步更新，6 项）。
- termlib `Terminal` 内置溢出菜单同步：`复制全部会话` + 可选 `onSessionTextRequested` 回调驱动的 `复制整个会话（选择文本）`；`TerminalScreen` 两个 `Terminal` 调用都传 `onSessionTextRequested = { sessionTextOpen = true }`。
- 菜单文案不再含英文 `scrollback`。
- 选择文本页仍走 1.13.1 折行规则（`smartJoin(..., lineWraps())`，只拼真折行、空行短行提示符保留换行）。
- 回归单测（`LongPressSelectionRegressionTest` 5→7 例）：⋮ 菜单含「复制全部会话」+「复制整个会话（选择文本）」且后者紧随其后、点击设 `sessionTextOpen = true`；源码不再含 `复制全部 scrollback` / `已复制全部 scrollback`；选区工具栏菜单模型与 termlib 菜单均含两项、含 `onSessionTextRequested`、选择页仍传 `lineWraps()`。

Redroid 实测（1.13.2 / code 46，alpine-key 主机 60×11 终端）：
- 终端打印 MOTD 样例后打开 ⋮ 菜单：`文件 (SFTP)` / `命令片段` / `搜索` / `复制当前屏` / **`复制全部会话`** / **`复制整个会话（选择文本）`** / `复制上一条命令输出` / `剪贴板历史…` …（`1.13.2-overflow-menu.png`）。
- 点「复制整个会话（选择文本）」→ 打开 `选择文本（整个会话）` 页，内容与 1.13.1 验证一致：`...are free software;` 合并、base64 折行命令合并为一行、`Welcome to Alpine!` + 空行 + 整段 Wiki 文本 + 空行 + `setup-alpine` + `AFTER_MARKER` + `$` 逐行对齐（`1.13.2-select-page-from-menu.png`、终端现场 `1.13.2-terminal-motd.png`）。
- 长按选区 → 工具栏「菜单 ▾」：`复制整个会话（选择文本）` / `复制全部会话` / `粘贴` / `保存副本…` / `保持屏幕常亮：开` / `清除`（`1.13.2-selection-menu.png`）。

单测与发版前置：**284 例全过**（+2）；期间发现 `/tmp/yuy-ca-test` 夹具证书 12-24 19:11 过期导致 `CertAuthRealSshdTest` 认证失败，已用 `ssh-keygen -s ca -I yuy-test -n hermes -V +365d id_user.pub` 重签（有效至 2027-12-25）后通过（非代码问题）。5 个 release APK（03:01 构建，versionCode 46 / 1.13.2）apksigner 通过，Redroid 1.13.1→1.13.2 覆盖安装成功。
局限：⋮ 菜单里「复制全部会话」与选区菜单里该项未单独抓 toast 截图（文案已由源码回归断言）；⋮ 菜单其余项行为未变。
