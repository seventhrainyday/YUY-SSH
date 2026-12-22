package com.yuy.ssh.ui.connections

import com.yuy.ssh.data.entity.AuthType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ConnectionQrTest {

    @Test
    fun encode_decode_roundtrip_with_unicode_and_specials() {
        val c = QrConnection(
            name = "生产 服务器",
            host = "203.0.113.10",
            port = 2222,
            username = "root",
            authType = AuthType.PRIVATE_KEY,
            vendor = "阿里云",
            region = "新加坡",
            groupName = "生产",
            tagNames = listOf("web", "nginx"),
            expireAt = 1_700_000_000_000L,
            notes = "a=b|c&d",
        )
        val encoded = ConnectionQr.encode(c)
        assertTrue(encoded.startsWith(ConnectionQr.PREFIX))
        assertFalse(encoded.contains("password", ignoreCase = true))
        assertEquals(c, ConnectionQr.decode(encoded))
    }

    @Test
    fun rejects_garbage_and_missing_host() {
        assertNull(ConnectionQr.decode("hello"))
        assertNull(ConnectionQr.decode("YUYSSH1:"))
        assertNull(ConnectionQr.decode("YUYSSH1:|name=onlyname"))
    }

    @Test
    fun blank_name_falls_back_to_host() {
        val d = ConnectionQr.decode("YUYSSH1:|name=|host=10.0.0.1|port=22|auth=PASSWORD")
        assertEquals("10.0.0.1", d?.name)
        assertEquals(22, d?.port)
        assertEquals(AuthType.PASSWORD, d?.authType)
    }
}
