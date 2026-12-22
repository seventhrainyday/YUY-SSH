package com.yuy.ssh.ui.connections

import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.MultiFormatReader
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.common.HybridBinarizer

/**
 * Minimal zxing decode of a QR code from a Y-plane (luminance) buffer.
 * CameraX ImageAnalysis gives YUV_420_888; we only need the Y plane (width * height bytes).
 * Pure Java/zxing -> unit-testable without Android.
 */
object QrDecoder {
    fun decodeLuminance(yBytes: ByteArray, width: Int, height: Int): String? = runCatching {
        val source = PlanarYUVLuminanceSource(yBytes, width, height, 0, 0, width, height, false)
        val bitmap = BinaryBitmap(HybridBinarizer(source))
        val reader = MultiFormatReader().apply {
            setHints(
                mapOf(
                    DecodeHintType.POSSIBLE_FORMATS to listOf(BarcodeFormat.QR_CODE),
                    DecodeHintType.TRY_HARDER to true,
                )
            )
        }
        reader.decodeWithState(bitmap).text
    }.getOrNull()
}
