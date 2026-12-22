# 阶段三（第 5 部分）— 二维码导入 / 导出连接（v1.5.0，阶段三完成）

## 编码（`ui/connections/ConnectionQr.kt`，纯 JVM）
- 文本格式：`YUYSSH1:` + URL 编码的 `key=value` 字段（name/host/port/user/auth/vendor/region/group/tags/expire/notes）
- **不含密码 / 私钥**；`tags` 逗号分隔（先 URL 解码再切分）
- `decode` 校验前缀与 host，缺 host 返回 null

## 导出
- 主机长按菜单「二维码」→ 弹窗：zxing 生成二维码位图（`QrCode.bitmap`）+ 文本 + 「复制文本」
- 依赖：`com.google.zxing:core:3.5.3`（Apache-2.0）

## 导入
- 工具 → 「二维码导入连接」→ 粘贴文本（或「从剪贴板粘贴」）→ `QrImportViewModel.import`
  → 解出字段 → `saveConnection` 新建连接（不写凭据，提示去编辑页补填）
- 未做摄像头扫码（避免引入 CameraX）；通过复制/粘贴文本完成跨设备传递

## 测试 / 产物
- `./gradlew testDebugUnitTest` → **95 tests, 0 failed**（新增 `ConnectionQrTest` 3：中文/特殊字符往返、垃圾输入拒绝、空名回退 host）
- 版本 1.5.0（versionCode 14）

## 阶段三状态：完成（1.4.0 → 1.5.0）
已知主机 · 代理管理 · 应用锁增强 · 密钥库 + Room 4→5 迁移 · 主机状态卡 · 到期提醒 · 片段增强 · 连接克隆 · 转发运行态 · 二维码导入导出
