# 阶段四 4E — 工程与验收（v1.6.0 · 阶段四收尾）

## CI（GitHub Actions）
`.github/workflows/ci.yml`：JDK 21 (temurin) + `gradle/actions/setup-gradle@v4`（Gradle 缓存）→
`testDebugUnitTest` → `lintDebug` → `assembleDebug` → 上传 debug APK / 测试报告 artifact。
**仓库里没有任何签名密钥**：release 签名只从环境变量 `YUY_KEYSTORE/YUY_KS_PASS/YUY_KEY_PASS/YUY_KEY_ALIAS` 读取（不设即不签）。

## Release：R8 混淆 + 资源压缩
- `isMinifyEnabled = true` + `isShrinkResources = true`
- `app/proguard-rules.pro`：保留 `com.yuy.ssh.**`、JSch(`com.jcraft.jsch/jzlib`)、BouncyCastle、
  termlib(`org.connectbot.terminal` + native 方法)、zxing、Room 生成类；`-dontwarn` 可选依赖
- **体积**（同一签名、同一源码，4D 后 vs 4E）：arm64-v8a 21,406,987 → **9,287,690 B（−56.6%）**；
  universal 30,181,492 → **18,234,436 B（−39.6%）**；x86_64 21,137,037 → 9,025,630 B

## Release 包冒烟（Redroid Android 13 x86_64，`app-x86_64-release.apk`，R8 后）
- 连接 + 终端：建主机 → 首次主机指纹确认 → 已连接 → `ls` → `ran: ls`
- SFTP：列目录 hello.txt；上传 50B → 目标出现 up.txt，无 `*.yuy-tmp-*` 残留（原子上传）
- 备份：设置 → 导出加密（口令）→ SAF 保存 740B；导入 → 同名冲突对话框 → 汇总对话框（连接1/已知主机1）
- 结论：R8 未破坏 JSch/termlib/反射路径

## 文档对齐
- README「已知未完成」删除 3 条已实现（最近使用 / 登录后命令 / 片段登录自动执行），改为真实剩余限制；
  工具页「阶段三占位」旧文案已清；Room 版本 v5→v6 更正；截图分「真机 / Robolectric」两组
- `docs/FINAL-report.md` 顶部标注当前版本 + 指向新文档
- `docs/licenses.md` 增补 zxing / camera / work，并做依赖树复核（仍全为宽松许可）
- `docs/DEVICE-ACCEPTANCE.md`：6 类机器 × 6 类检查项清单 + 诊断包说明 + 已跑冒烟记录
- 新功能：**设置 → 导出诊断包**（版本 + 设备 + 数据量 + 脱敏日志环形缓冲，不含密码/私钥/口令）

## 测试
`./gradlew testDebugUnitTest` → 112 tests / 0 failed（4E 未加单测，见 CI 由 lint/assemble 门禁）

## 收尾
- 版本 1.6.0（versionCode 20），tag `v1.6.0`，GitHub release 附 5 个 ABI APK + release notes（按子阶段）
