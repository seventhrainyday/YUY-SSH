# 6D 性能对比（1.12.0）

环境：本机 Linux 容器（3 核，JVM 21 / Robolectric 4.18），真实 OpenSSH 9.2（bookworm 解包，127.0.0.1:22025，纯公钥）；
Redroid 13 x86_64 用于设备冷启动数字。复现命令：

```bash
./gradlew testDebugUnitTest --tests "com.yuy.ssh.perf.PerfBenchmarkTest"
adb -s redroid-tunnel:5555 shell 'am force-stop com.yuy.ssh; am start -W -n com.yuy.ssh/.MainActivity'
```

## 结果（`PERF|` 行，3 次取中位数；源码 `app/src/test/java/com/yuy/ssh/perf/PerfBenchmarkTest.kt`）

| 路径 | 数据规模 | 耗时（中位数） | 说明 |
|---|---|---|---|
| 同步载荷加密（PassphraseCrypto，PBKDF2 120k + AES-256-GCM） | 64 KB | **119 ms** | 主要是 PBKDF2 120k 轮；~60ms/方向 属设计内成本 |
| 同步载荷解密 | 64 KB | **118 ms** | 同上；页面手动同步/自动同步均只做 1 次 |
| 三路合并 SyncMerge.merge（1 本地改 + 1 远程改 + 1 新增 + 1 删除） | 300 台主机 | **7 ms** | 合并本身不是瓶颈 |
| 备份编码 BackupCodec.encode / decode | 300 台主机（JSON 97 KB） | **1 ms / 2 ms** | |
| SFTP 列表过滤排序 `SftpFormat.filterAndSort` | 5000 项 | **2 ms**（空查询）/ 1 ms（带查询） | UI 层过滤无压力 |
| SFTP 列目录（真实 sshd） | `/usr/bin` 485 项 | **42 ms** | 网络/协议开销为主 |
| SFTP 上传 1 MB（真实 sshd，loopback） | 1 MB | **4 ms**（≈250 MB/s） | 本机 loopback 上限参考 |
| SFTP 下载 1 MB（真实 sshd，loopback） | 1 MB | **4 ms**（≈250 MB/s） | 同上 |

设备冷启动（Redroid，release 1.12.0，软件渲染，`am start -W`）：

- `TotalTime`：**1662 ms / 1750 ms**（两次，force-stop 后冷启动；Redroid 软件渲染，数值明显高于物理机，仅作同环境对比基线）。

## 结论 / 边界（如实）

- 6D 新增功能（双栏互传、小部件片段）不引入常驻开销：双栏复制逐文件走现有 `download`+`upload` 流（1 MB 级在本机 4 ms 量级，实际耗时取决于网络）；
  小部件查询两条 SQL（`topHostsForWidget` + `snippets.getAll`），不启动后台任务。
- 同步的主要耗时是 PBKDF2（~60 ms/次），与载荷大小关系不大（64 KB 与 3 KB 实测相差 <10 ms）。
- **未做与 JuiceSSH / Termius 的对比**：本环境没有这两款闭源 App 的 APK，也没有物理真机；不编造对比数据。
  本表是模块级实测 + 与预算（同步 < 1 s、合并 < 50 ms、列表 < 200 ms）的对照。
