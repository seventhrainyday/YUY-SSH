# 阶段四 4C — 二维码摄像头扫码（v1.5.3）

## 方案（已确认）
**CameraX 取帧 + zxing-core 解码**（复用已有 `com.google.zxing:core:3.5.3`）。
- 取舍：ML Kit 条码识别率更好但依赖更大且受 Google API 条款 / 需 Play 服务；zxing-core 为 Apache-2.0、纯 Java、无 Google 依赖。
- 新增依赖（均 Apache-2.0）：`androidx.camera:camera-core/camera2/lifecycle/view:1.4.1`

## 实现
- `QrDecoder.decodeLuminance(yBytes,w,h)`：CameraX `ImageAnalysis` 的 YUV Y 平面 → `PlanarYUVLuminanceSource` → zxing `MultiFormatReader`（QR_CODE + TRY_HARDER）
- `QrScanScreen`：`PreviewView` + `ImageAnalysis`（`KEEP_ONLY_LATEST`，节流 250ms）；权限被拒 → 说明用途 + 「授予相机权限」/「改用粘贴文本导入」兜底
- 权限说明文案：「只用于读取二维码内容，不保存照片、不上传」
- 扫到非 `YUYSSH1:` 内容 → 友好错误「这不是 YUY-SSH 的连接二维码」
- 扫到合法 → 走 `QrImportViewModel.import`（同粘贴导入），提示「已导入…请到编辑页补填凭据」；可「继续扫描」
- 入口：二维码导入页 →「扫描二维码」；`qr-scan` 路由
- Manifest：`CAMERA` 权限、`uses-feature camera required=false`

## 测试
- 新增 `QrDecoderTest`（2）：QR→Y 平面解码往返（含 YUYSSH1 编码文本）、空帧返回 null
- `./gradlew testDebugUnitTest` → **105 tests / 0 failed**
- 版本 1.5.3（versionCode 17）

## 已知限制
- 摄像头扫码为 Robolectric 下不可验证，**真机未验**（需真机确认对焦/权限流程）
- 仅 QR 码；不识别其它条码格式
