package com.yuy.ssh.ui.connections

import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class QrDecoderTest {

    private fun luminanceOf(text: String, size: Int = 240): ByteArray {
        val m = QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, size, size)
        val bytes = ByteArray(size * size)
        for (y in 0 until size) for (x in 0 until size) {
            bytes[y * size + x] = if (m.get(x, y)) 0 else 255.toByte()
        }
        return bytes
    }

    @Test
    fun decodes_a_connection_qr() {
        val text = ConnectionQr.encode(
            QrConnection(name = "prod", host = "203.0.113.9", port = 2222, username = "root")
        )
        assertEquals(text, QrDecoder.decodeLuminance(luminanceOf(text), 240, 240))
    }

    @Test
    fun returns_null_for_blank_frames() {
        assertNull(QrDecoder.decodeLuminance(ByteArray(240 * 240), 240, 240))
    }
}
