package com.yuy.ssh.perf

import androidx.test.core.app.ApplicationProvider
import com.yuy.ssh.backup.BackupCodec
import com.yuy.ssh.backup.BackupConnection
import com.yuy.ssh.backup.BackupData
import com.yuy.ssh.backup.PassphraseCrypto
import com.yuy.ssh.ssh.JschEngine
import com.yuy.ssh.ssh.SftpEntry
import com.yuy.ssh.ssh.SshAuth
import com.yuy.ssh.ssh.SshConnectConfig
import com.yuy.ssh.sync.SyncKinds
import com.yuy.ssh.sync.SyncMerge
import com.yuy.ssh.sync.SyncSnapshot
import com.yuy.ssh.sync.Tombstone
import com.yuy.ssh.ui.sftp.SftpFormat
import com.yuy.ssh.ui.sftp.SftpSort
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayOutputStream
import java.io.File
import kotlin.random.Random

/**
 * 6D 性能基准（非断言型，打印 `PERF|` 行，结果记入 docs/PHASE6D-perf.md）。
 * 纯逻辑部分在 Robolectric（真实 org.json）里跑；SFTP 部分打真实 OpenSSH 22025（夹具缺省则跳过）。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PerfBenchmarkTest {

    private inline fun <T> timed(label: String, warmup: Int = 1, runs: Int = 3, block: () -> T): T {
        repeat(warmup) { block() }
        var last: T? = null
        val times = ArrayList<Long>()
        repeat(runs) {
            val t0 = System.nanoTime()
            last = block()
            times += (System.nanoTime() - t0) / 1_000_000
        }
        println("PERF| $label | runs(ms)=$times | median=${times.sorted()[times.size / 2]}ms")
        return last as T
    }

    private fun conn(name: String, host: String, notes: String = "") = BackupConnection(
        name = name, host = host, port = 22, username = "root", authType = "PASSWORD",
        secret = "", postLoginCommand = "", vendor = "", region = "", expireAt = -1L,
        notes = notes, group = "g", tags = listOf("t1", "t2"), isFavorite = false,
        jumps = emptyList(), proxyName = "",
    )

    @Test
    fun crypto_sync_merge_codec_sort_benchmarks() {
        // 1) 同步密码加密/解密 64KB 载荷
        val payload = ByteArray(64 * 1024) { (it % 251).toByte() }
        val enc = timed("PassphraseCrypto.encrypt 64KB (PBKDF2 120k + AES-GCM)") {
            PassphraseCrypto.encrypt("bench-pass", payload)
        }
        val dec = timed("PassphraseCrypto.decrypt 64KB") {
            PassphraseCrypto.decrypt("bench-pass", enc)
        }
        assertTrue(dec.contentEquals(payload))

        // 2) 三路合并：300 台主机，本地改 1 台、远程加 1 台、删 1 台
        val baseList = (1..300).map { conn("h$it", "10.0.0.$it") }
        val localList = baseList.mapIndexed { i, c -> if (i == 0) c.copy(notes = "local-edit") else c } + conn("h301", "10.0.1.1")
        val remoteList = baseList.filterIndexed { i, _ -> i != 299 }.mapIndexed { i, c -> if (i == 5) c.copy(notes = "remote-edit") else c }
        val baseSnap = SyncSnapshot.from(BackupData(connections = baseList))
        val localSnap = SyncSnapshot.from(BackupData(connections = localList))
        val remoteSnap = SyncSnapshot.from(BackupData(connections = remoteList))
        val localTomb = SyncMerge.localDeletions(baseSnap, localSnap, 1000L)
        val res = timed("SyncMerge.merge 300 hosts (1 local edit, 1 remote edit, 1 add, 1 delete)") {
            SyncMerge.merge(
                baseSnap, emptyList(), localSnap, localTomb, remoteSnap,
                listOf(Tombstone(SyncKinds.CONNECTION, "h300", 900L)), 950L, 1000L,
            )
        }
        assertTrue(res.conflicts.isEmpty())
        assertTrue(res.data.connections.size == 300)

        // 3) 备份编解码：300 台主机
        val data = BackupData(connections = baseList)
        val json = timed("BackupCodec.encode 300 hosts") { BackupCodec.encode(data) }
        timed("BackupCodec.decode 300 hosts") { BackupCodec.decode(json) }
        println("PERF| BackupCodec json size 300 hosts = ${json.length / 1024} KB")

        // 4) SFTP 列表过滤排序：5000 项
        val entries = (1..5000).map { i ->
            SftpEntry(
                name = "file-$i-${if (i % 3 == 0) ".log" else ".txt"}",
                path = "/data/file-$i.txt",
                isDir = i % 10 == 0,
                size = Random(i).nextLong(0, 1_000_000),
                modifiedAt = 1_700_000_000_000L + i * 1000L,
            )
        }
        timed("SftpFormat.filterAndSort 5000 entries (query='', sort=NAME)") {
            SftpFormat.filterAndSort(entries, "", false, SftpSort.NAME, true)
        }
        timed("SftpFormat.filterAndSort 5000 entries (query='file-49')") {
            SftpFormat.filterAndSort(entries, "file-49", false, SftpSort.SIZE, false)
        }
    }

    @Test
    fun real_sftp_list_and_download_throughput() {
        val dir = File("/tmp/yuy-ca-test")
        assumeTrue("需要 /tmp/yuy-ca-test 夹具（sshd 22025）", File(dir, "id_user").exists())
        val pem = File(dir, "id_user").readText()
        val engine = JschEngine()
        val sftp = engine.openSftp(
            SshConnectConfig(
                host = "127.0.0.1", port = 22025, username = "hermes",
                auth = SshAuth.PrivateKey(pem, null, null), connectTimeoutMs = 10_000,
            ),
            verifier = { true },
        )
        try {
            val listed = timed("SFTP list /usr/bin (real sshd 22025)") { sftp.list("/usr/bin") }
            println("PERF| /usr/bin entries = ${listed.size}")

            // 1MB 上传 + 下载吞吐（/tmp/yuy-ca-test/bench1m.bin 由测试生成）
            val mb = ByteArray(1024 * 1024) { (it * 7 % 251).toByte() }
            val remote = "/tmp/yuy-ca-test/bench1m.bin"
            timed("SFTP upload 1MB (real sshd)") {
                sftp.upload(remote, java.io.ByteArrayInputStream(mb), mb.size.toLong()) { _, _ -> true }
            }
            timed("SFTP download 1MB (real sshd)") {
                val out = ByteArrayOutputStream()
                sftp.download(remote, out) { _, _ -> true }
                assertTrue(out.size() == mb.size)
            }
            runCatching { sftp.delete(remote) }
        } finally {
            runCatching { sftp.close() }
        }
    }
}
