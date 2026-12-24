package com.yuy.ssh.sync

import com.yuy.ssh.backup.BackupConnection
import com.yuy.ssh.backup.BackupData
import com.yuy.ssh.backup.BackupSettings
import com.yuy.ssh.backup.BackupSnippet
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** 6B: 三路合并 / 墓碑 / 冲突 规则（纯逻辑，不碰网络和数据库）。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SyncMergeTest {

    private fun conn(name: String, host: String = "10.0.0.1", notes: String = "") = BackupConnection(
        name = name, host = host, port = 22, username = "root", authType = "PASSWORD",
        secret = "", postLoginCommand = "", vendor = "", region = "", expireAt = -1L,
        notes = notes, group = "", tags = emptyList(), isFavorite = false,
        jumps = emptyList(), proxyName = "",
    )

    private fun snap(vararg conns: BackupConnection, settings: BackupSettings? = null) =
        SyncSnapshot.from(BackupData(connections = conns.toList(), settings = settings))

    private fun merge(
        base: SyncSnapshot?,
        local: SyncSnapshot,
        remote: SyncSnapshot,
        baseTomb: List<Tombstone> = emptyList(),
        localTomb: List<Tombstone> = emptyList(),
        remoteTomb: List<Tombstone> = emptyList(),
        remoteAt: Long = 1_000L,
        now: Long = 2_000L,
    ) = SyncMerge.merge(base, baseTomb, local, localTomb, remote, remoteTomb, remoteAt, now)

    @Test
    fun local_edit_only_is_merged() {
        val base = snap(conn("a", notes = "x"))
        val local = snap(conn("a", notes = "y"))
        val remote = snap(conn("a", notes = "x"))
        val r = merge(base, local, remote)
        assertTrue(r.conflicts.isEmpty())
        // 合并结果就是本地版本 → 本地无需改（只需要上传）
        assertFalse(r.localChanged)
        assertEquals("y", r.data.connections.single().notes)
    }

    @Test
    fun remote_edit_only_is_applied() {
        val base = snap(conn("a", notes = "x"))
        val local = snap(conn("a", notes = "x"))
        val remote = snap(conn("a", notes = "y"))
        val r = merge(base, local, remote)
        assertTrue(r.conflicts.isEmpty())
        assertTrue(r.localChanged)
        assertEquals("y", r.data.connections.single().notes)
    }

    @Test
    fun both_edit_same_item_is_conflict_not_silent_overwrite() {
        val base = snap(conn("a", host = "10.0.0.1"))
        val local = snap(conn("a", host = "10.0.0.2"))
        val remote = snap(conn("a", host = "10.0.0.3"))
        val r = merge(base, local, remote)
        assertEquals(1, r.conflicts.size)
        assertEquals(SyncKinds.CONNECTION, r.conflicts[0].kind)
        assertEquals("a", r.conflicts[0].key)
        assertEquals("两边都修改", r.conflicts[0].reason)
    }

    @Test
    fun delete_on_local_propagates_with_tombstone() {
        val base = snap(conn("a"), conn("b"))
        val local = snap(conn("a"))
        val remote = snap(conn("a"), conn("b"))
        val localTomb = SyncMerge.localDeletions(base, local, now = 2_000L)
        assertEquals(listOf(Tombstone(SyncKinds.CONNECTION, "b", 2_000L)), localTomb)
        val r = merge(base, local, remote, localTomb = localTomb)
        assertTrue(r.conflicts.isEmpty())
        assertEquals(listOf("a"), r.data.connections.map { it.name })
        assertTrue(r.tombstones.any { it.kind == SyncKinds.CONNECTION && it.key == "b" })
    }

    @Test
    fun stale_device_with_other_edit_does_not_resurrect_deleted_host() {
        // A 删了 b；B 离线时只改了 a（b 没动）→ 合并后 b 仍删除，a 的修改保留
        val base = snap(conn("a", notes = "x"), conn("b"))
        val local = snap(conn("a", notes = "y"), conn("b"))
        val remote = snap(conn("a", notes = "x"))
        val remoteTomb = listOf(Tombstone(SyncKinds.CONNECTION, "b", 1_500L))
        val r = merge(base, local, remote, remoteTomb = remoteTomb)
        assertTrue(r.conflicts.isEmpty())
        assertTrue(r.localChanged)
        assertEquals(listOf("a"), r.data.connections.map { it.name })
        assertEquals("y", r.data.connections.single().notes)
        assertTrue(r.tombstones.any { it.key == "b" })
    }

    @Test
    fun delete_vs_modify_is_conflict() {
        val base = snap(conn("a", notes = "x"), conn("b", notes = "x"))
        val local = snap(conn("b", notes = "y")) // 本地删 a、改 b
        val remote = snap(conn("a", notes = "z")) // 远程改 a、删 b
        val r = merge(
            base, local, remote,
            localTomb = listOf(Tombstone(SyncKinds.CONNECTION, "a", 2_000L)),
            remoteTomb = listOf(Tombstone(SyncKinds.CONNECTION, "b", 1_500L)),
        )
        assertEquals(2, r.conflicts.size)
        assertEquals(setOf("本地删除，远程有改动", "远程删除，本地有改动"), r.conflicts.map { it.reason }.toSet())
    }

    @Test
    fun recreate_after_delete_drops_old_tombstone() {
        // 上一轮：b 被删（base 里只有 a + 墓碑 b）。现在本地重新创建 b2 → 墓碑应被丢弃，不算冲突
        val base = snap(conn("a"))
        val local = snap(conn("a"), conn("b", host = "10.0.0.9"))
        val remote = snap(conn("a"))
        val remoteTomb = listOf(Tombstone(SyncKinds.CONNECTION, "b", 1_500L))
        val r = merge(base, local, remote, baseTomb = remoteTomb, remoteTomb = remoteTomb)
        assertTrue(r.conflicts.isEmpty())
        assertEquals("10.0.0.9", r.data.connections.first { it.name == "b" }.host)
        assertTrue(r.tombstones.none { it.key == "b" })
    }

    @Test
    fun settings_merge_field_wise_and_local_wins_on_same_field() {
        val base = snap(settings = BackupSettings(themeMode = "LIGHT", terminalFontSp = 10f))
        val local = snap(settings = BackupSettings(themeMode = "DARK", terminalFontSp = 10f))
        val remote = snap(settings = BackupSettings(themeMode = "LIGHT", terminalFontSp = 12f))
        val r = merge(base, local, remote)
        assertTrue(r.conflicts.isEmpty())
        assertEquals("DARK", r.data.settings?.themeMode)
        assertEquals(12f, r.data.settings?.terminalFontSp)

        // 两边都改同一字段 → 以本地为准（不弹冲突）
        val r2 = merge(
            base,
            snap(settings = BackupSettings(themeMode = "DARK")),
            snap(settings = BackupSettings(themeMode = "SYSTEM")),
        )
        assertTrue(r2.conflicts.isEmpty())
        assertEquals("DARK", r2.data.settings?.themeMode)
    }

    @Test
    fun snippet_and_password_kinds_merge_by_key() {
        val base = SyncSnapshot.from(BackupData(snippets = listOf(BackupSnippet("ops", "df", "df -h"))))
        val local = SyncSnapshot.from(
            BackupData(snippets = listOf(BackupSnippet("ops", "df", "df -h"), BackupSnippet("ops", "free", "free -m")))
        )
        val remote = SyncSnapshot.from(BackupData(snippets = listOf(BackupSnippet("ops", "df", "df -h"))))
        val r = merge(base, local, remote)
        assertEquals(2, r.data.snippets.size)
        assertEquals(setOf("df", "free"), r.data.snippets.map { it.title }.toSet())
    }

    @Test
    fun payload_codec_roundtrip_with_tombstones() {
        val p = SyncPayload(
            syncVersion = 7,
            deviceId = "dev-1",
            updatedAt = 1234L,
            data = BackupData(connections = listOf(conn("a", host = "h1"))),
            tombstones = listOf(Tombstone(SyncKinds.CONNECTION, "b", 99L), Tombstone(SyncKinds.PASSWORD, "pw", 100L)),
        )
        val q = SyncCodec.decode(SyncCodec.encode(p))
        assertEquals(p, q)
    }

    @Test
    fun same_data_ignores_list_order() {
        val a = BackupData(connections = listOf(conn("a"), conn("b")))
        val b = BackupData(connections = listOf(conn("b"), conn("a")))
        assertTrue(SyncMerge.sameData(a, b))
        assertFalse(SyncMerge.sameData(a, BackupData(connections = listOf(conn("a")))))
    }

    @Test
    fun empty_base_two_sides_adding_different_hosts_merges_both() {
        val r = merge(null, snap(conn("a")), snap(conn("b")))
        assertTrue(r.conflicts.isEmpty())
        assertEquals(setOf("a", "b"), r.data.connections.map { it.name }.toSet())
        assertNull(r.data.settings)
    }

    @Test
    fun order_only_conflict_resolves_to_remote_newer_writer_without_dialog() {
        // 两台设备都拖了顺序（只差 sortOrder）；远程版本号更新 → 取远程，不弹冲突
        val base = snap(conn("a").copy(sortOrder = 0), conn("b").copy(sortOrder = 1))
        val local = snap(conn("a").copy(sortOrder = 1), conn("b").copy(sortOrder = 0))
        val remote = snap(conn("a").copy(sortOrder = 5), conn("b").copy(sortOrder = 3))
        val r = merge(base, local, remote, remoteAt = 500L)
        assertTrue(r.conflicts.isEmpty())
        assertEquals(5, r.data.connections.first { it.name == "a" }.sortOrder)
        assertEquals(3, r.data.connections.first { it.name == "b" }.sortOrder)
        assertTrue(r.localChanged)
    }

    @Test
    fun order_one_sided_change_propagates() {
        val base = snap(conn("a").copy(sortOrder = 0), conn("b").copy(sortOrder = 1))
        val local = snap(conn("a").copy(sortOrder = 0), conn("b").copy(sortOrder = 1))
        val remote = snap(conn("a").copy(sortOrder = 2), conn("b").copy(sortOrder = 1))
        val r = merge(base, local, remote)
        assertTrue(r.conflicts.isEmpty())
        assertEquals(2, r.data.connections.first { it.name == "a" }.sortOrder)
    }

    @Test
    fun order_plus_real_edit_conflict_still_conflicts() {
        val base = snap(conn("a", notes = "x").copy(sortOrder = 0))
        val local = snap(conn("a", notes = "x").copy(sortOrder = 1))
        val remote = snap(conn("a", notes = "y").copy(sortOrder = 2))
        val r = merge(base, local, remote, remoteAt = 500L)
        assertEquals(1, r.conflicts.size)
    }

    @Test
    fun group_order_syncs_and_order_only_conflict_takes_remote() {
        val base = SyncSnapshot.from(BackupData(groups = listOf(com.yuy.ssh.backup.BackupGroup("g1", 0), com.yuy.ssh.backup.BackupGroup("g2", 1))))
        val local = SyncSnapshot.from(BackupData(groups = listOf(com.yuy.ssh.backup.BackupGroup("g1", 1), com.yuy.ssh.backup.BackupGroup("g2", 0))))
        val remote = SyncSnapshot.from(BackupData(groups = listOf(com.yuy.ssh.backup.BackupGroup("g1", 3), com.yuy.ssh.backup.BackupGroup("g2", 2))))
        val r = merge(base, local, remote, remoteAt = 700L)
        assertTrue(r.conflicts.isEmpty())
        assertEquals(listOf(3, 2), r.data.groups.map { it.sortOrder })
    }
}
