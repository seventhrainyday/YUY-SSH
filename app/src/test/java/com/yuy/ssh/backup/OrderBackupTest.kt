package com.yuy.ssh.backup

import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** 1.13: sortOrder（主机/分组）随备份编解码往返保留；旧备份缺字段时默认 0。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class OrderBackupTest {

    @Test
    fun sort_order_and_groups_roundtrip() {
        val data = BackupData(
            connections = listOf(
                BackupConnection(
                    name = "a", host = "10.0.0.1", port = 22, username = "root", authType = "PASSWORD",
                    secret = "", postLoginCommand = "", vendor = "", region = "", expireAt = -1L,
                    notes = "", group = "g1", tags = emptyList(), isFavorite = false,
                    jumps = emptyList(), proxyName = "", sortOrder = 4,
                ),
            ),
            groups = listOf(BackupGroup("g1", 2), BackupGroup("g2", 0)),
        )
        val decoded = BackupCodec.decode(BackupCodec.encode(data))
        assertEquals(4, decoded.connections.single().sortOrder)
        assertEquals(listOf("g1" to 2, "g2" to 0), decoded.groups.map { it.name to it.sortOrder })
    }

    @Test
    fun old_backup_without_order_fields_decodes_as_zero() {
        val legacy = """{"version":3,"connections":[{"name":"x","host":"1.2.3.4","port":22,"username":"root","authType":"PASSWORD"}]}"""
        val decoded = BackupCodec.decode(legacy)
        assertEquals(0, decoded.connections.single().sortOrder)
        assertEquals(emptyList<BackupGroup>(), decoded.groups)
    }
}
