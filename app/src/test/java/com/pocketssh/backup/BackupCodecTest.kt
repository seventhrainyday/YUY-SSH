package com.pocketssh.backup

import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class BackupCodecTest {

    @Test
    fun encode_decode_roundtrip() {
        val data = BackupData(
            version = 2,
            connections = listOf(
                BackupConnection(
                    name = "vps-a", host = "10.0.0.1", port = 2222, username = "root",
                    authType = "PRIVATE_KEY", secret = "-----BEGIN...-----", postLoginCommand = "tmux a",
                    vendor = "Vendor", region = "HK", expireAt = 1893456000000L, notes = "note",
                    group = "prod", tags = listOf("t1", "t2"), isFavorite = true,
                    jumps = listOf("bastion"), proxyName = "",
                ),
                BackupConnection(
                    name = "b", host = "h", port = 22, username = "u", authType = "PASSWORD",
                    secret = "pw", postLoginCommand = "", vendor = "", region = "", expireAt = -1L,
                    notes = "", group = "", tags = emptyList(), isFavorite = false,
                    jumps = emptyList(), proxyName = "",
                ),
            ),
            snippets = listOf(BackupSnippet("ops", "df", "df -h")),
            knownHosts = listOf(BackupKnownHost("10.0.0.1", 2222, "ssh-ed25519", "SHA256:abc")),
            proxies = listOf(BackupProxy("corp", "SOCKS5", "127.0.0.1", 1080, "u", "p")),
            portForwards = listOf(
                BackupPortForward("vps-a", "LOCAL", "127.0.0.1", 8080, "127.0.0.1", 80, true),
                BackupPortForward("vps-a", "DYNAMIC", "127.0.0.1", 1080, "", 0, false),
            ),
        )
        val json = BackupCodec.encode(data)
        assertEquals(data, BackupCodec.decode(json))
    }
}
