package com.yuy.ssh.ui.qr

import android.Manifest
import android.content.pm.PackageManager
import android.os.SystemClock
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.yuy.ssh.ui.connections.ConnectionQr
import com.yuy.ssh.ui.connections.QrDecoder
import java.util.concurrent.Executors

/**
 * Camera QR scanning (CameraX frame analysis + zxing-core decode).
 * The camera only reads a QR; nothing is stored. If permission is denied we keep
 * the paste-text import as a fallback.
 */
@Composable
fun QrScanScreen(
    onBack: () -> Unit,
    viewModel: QrImportViewModel = hiltViewModel(),
) {
    val ctx = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val message by viewModel.message.collectAsStateWithLifecycle()
    var granted by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        )
    }
    var scanError by remember { mutableStateOf<String?>(null) }
    var handled by remember { mutableStateOf(false) }

    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        granted = ok
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 4.dp, end = 12.dp, top = 8.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回") }
            Text("扫描连接二维码", style = MaterialTheme.typography.titleLarge)
        }

        if (!granted) {
            Column(modifier = Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "扫描二维码需要相机权限：只用于读取二维码内容，不保存照片、不上传。",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Button(onClick = { permLauncher.launch(Manifest.permission.CAMERA) }) { Text("授予相机权限") }
                TextButton(onClick = onBack) { Text("改用粘贴文本导入") }
            }
            return@Column
        }

        val previewView = remember { PreviewView(ctx).apply { scaleType = PreviewView.ScaleType.FILL_CENTER } }
        DisposableEffect(granted) {
            val executor = Executors.newSingleThreadExecutor()
            val analysis = ImageAnalysis.Builder()
                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                .build()
            var lastAt = 0L
            analysis.setAnalyzer(executor) { proxy ->
                try {
                    val now = SystemClock.elapsedRealtime()
                    if (now - lastAt < 250 || handled) return@setAnalyzer
                    lastAt = now
                    val text = decodeFrame(proxy)
                    if (text != null) {
                        if (ConnectionQr.decode(text) != null) {
                            handled = true
                            scanError = null
                            viewModel.import(text)
                        } else {
                            scanError = "这不是 YUY-SSH 的连接二维码（应以 YUYSSH1: 开头）"
                        }
                    }
                } catch (_: Throwable) {
                    // ignore frame errors
                } finally {
                    proxy.close()
                }
            }
            val future = ProcessCameraProvider.getInstance(ctx)
            future.addListener({
                try {
                    val provider = future.get()
                    val preview = Preview.Builder().build()
                    preview.setSurfaceProvider(previewView.surfaceProvider)
                    provider.unbindAll()
                    provider.bindToLifecycle(lifecycleOwner, CameraSelector.DEFAULT_BACK_CAMERA, preview, analysis)
                } catch (_: Throwable) {
                }
            }, ContextCompat.getMainExecutor(ctx))
            onDispose {
                runCatching { future.get().unbindAll() }
                runCatching { analysis.clearAnalyzer() }
                executor.shutdown()
            }
        }
        AndroidView(factory = { previewView }, modifier = Modifier.fillMaxWidth().aspectRatio(1f))

        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                "对准另一台设备上的「导出二维码」。扫码内容不含密码，导入后请到编辑页补填凭据。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            scanError?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
            }
            message?.let {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary, modifier = Modifier.weight(1f))
                    TextButton(onClick = { viewModel.clearMessage(); handled = false }) { Text("继续扫描") }
                }
            }
        }
    }
}

@androidx.annotation.OptIn(ExperimentalGetImage::class)
private fun decodeFrame(proxy: androidx.camera.core.ImageProxy): String? {
    val img = proxy.image ?: return null
    val plane = img.planes[0]
    val buf = plane.buffer
    val w = img.width
    val h = img.height
    val stride = plane.rowStride
    val bytes = ByteArray(w * h)
    for (row in 0 until h) {
        buf.position(row * stride)
        buf.get(bytes, row * w, minOf(w, stride))
    }
    return QrDecoder.decodeLuminance(bytes, w, h)
}
