package com.yuy.ssh.sync

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.yuy.ssh.backup.BackupManager
import com.yuy.ssh.backup.PassphraseCrypto
import com.yuy.ssh.data.crypto.Cipher
import com.yuy.ssh.data.crypto.SecretEnvelope
import com.yuy.ssh.data.crypto.SecretsStore
import com.yuy.ssh.data.db.AppDatabase
import com.yuy.ssh.data.entity.AuthType
import com.yuy.ssh.data.repo.ConnectionInput
import com.yuy.ssh.data.repo.ConnectionRepository
import com.yuy.ssh.data.repo.PortForwardRepository
import com.yuy.ssh.data.repo.SnippetRepository
import com.yuy.ssh.data.settings.AppSettings
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.BufferedInputStream
import java.io.Closeable
import java.io.File
import java.io.InputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.Base64
import java.util.Random

/**
 * 6B 同步端到端测试：两个独立「设备」（各自独立的 Room 库 / SharedPreferences / 加密 base 文件，
 * 同一套真实的 SyncManager + BackupManager + PassphraseCrypto 代码），通过真实 HTTP（本机
 * 127.0.0.1 上的最小 WebDAV 服务：GET/PUT + Basic Auth）同步同一份密文文件。
 *
 * 说明：这是设备 B 的模拟（双设备真机不可得时用 Robolectric 跑真实 HTTP + 真实 SQLite）；
 * 设备 A 的真实 UI 验收在 Redroid 上另做（见 docs/DEVICE-ACCEPTANCE.md §18）。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SyncManagerTest {

    private val syncPass = "sync-pass-1"
    private val davUser = "dav-user"
    private val davPass = "dav-pass"

    private class SimpleCipher : Cipher {
        override fun encrypt(plaintext: ByteArray): SecretEnvelope {
            val iv = ByteArray(12).also { Random().nextBytes(it) }
            val out = ByteArray(plaintext.size) { i -> (plaintext[i].toInt() xor iv[i % iv.size].toInt()).toByte() }
            return SecretEnvelope(out, iv, 1)
        }
        override fun decrypt(envelope: SecretEnvelope): ByteArray =
            ByteArray(envelope.ciphertext.size) { i ->
                (envelope.ciphertext[i].toInt() xor envelope.iv[i % envelope.iv.size].toInt()).toByte()
            }
    }

    /** 最小的 WebDAV 文件服务：GET / PUT，Basic Auth；只存一份密文（与真实服务器一样看不到明文）。 */
    class SharedStore { @Volatile var bytes: ByteArray? = null; @Volatile var puts: Int = 0 }

    private class MiniWebDav(
        private val port: Int = 0,
        private val user: String,
        private val pass: String,
        private val store: SharedStore,
    ) : Closeable {
        private val server = ServerSocket(port, 50, InetAddress.getByName("127.0.0.1"))
        val actualPort: Int get() = server.localPort
        val url: String get() = "http://127.0.0.1:$actualPort/dav/yuy-ssh-sync.enc"
        private val thread = Thread { acceptLoop() }.apply { isDaemon = true; start(); }

        private fun acceptLoop() {
            while (!server.isClosed) {
                try {
                    server.accept().use { handle(it) }
                } catch (e: Exception) {
                    if (server.isClosed) break
                }
            }
        }

        private fun readLine(input: InputStream): String? {
            val sb = StringBuilder()
            while (true) {
                val c = input.read()
                if (c < 0) return if (sb.isEmpty()) null else sb.toString()
                if (c == '\n'.code) return sb.toString().trimEnd('\r')
                sb.append(c.toChar())
            }
        }

        private fun handle(s: Socket) {
            s.soTimeout = 5000
            val input = BufferedInputStream(s.getInputStream())
            val line = readLine(input) ?: return
            val parts = line.split(" ")
            val method = parts[0]
            var contentLength = 0
            var auth: String? = null
            while (true) {
                val h = readLine(input) ?: break
                if (h.isEmpty()) break
                val idx = h.indexOf(':')
                if (idx > 0) {
                    val k = h.substring(0, idx).trim().lowercase()
                    val v = h.substring(idx + 1).trim()
                    if (k == "content-length") contentLength = v.toIntOrNull() ?: 0
                    if (k == "authorization") auth = v
                }
            }
            val body = ByteArray(contentLength)
            var off = 0
            while (off < contentLength) {
                val n = input.read(body, off, contentLength - off)
                if (n < 0) break
                off += n
            }
            fun respond(code: Int, reason: String, payload: ByteArray? = null) {
                val out = s.getOutputStream()
                val head = "HTTP/1.1 $code $reason\r\nConnection: close\r\n" +
                    "Content-Length: ${payload?.size ?: 0}\r\n\r\n"
                out.write(head.toByteArray())
                if (payload != null) out.write(payload)
                out.flush()
            }
            val expected = "Basic " + Base64.getEncoder().encodeToString("$user:$pass".toByteArray())
            if (auth != expected) { respond(401, "Unauthorized"); return }
            when (method) {
                "GET" -> { val b = store.bytes; if (b == null) respond(404, "Not Found") else respond(200, "OK", b) }
                "PUT" -> { store.bytes = body; store.puts++; respond(201, "Created") }
                else -> respond(405, "Method Not Allowed")
            }
        }

        override fun close() { runCatching { server.close() } }
    }

    private inner class Device(tag: String) {
        private val app: Context = ApplicationProvider.getApplicationContext()
        val db: AppDatabase = Room.inMemoryDatabaseBuilder(app, AppDatabase::class.java).allowMainThreadQueries().build()
        val secrets = SecretsStore(db.secretDao(), SimpleCipher())
        val repo = ConnectionRepository(db.connectionDao(), db.groupDao(), db.tagDao(), db.proxyDao(), secrets)
        val bm = BackupManager(
            connectionRepo = repo,
            snippetRepo = SnippetRepository(db.snippetDao()),
            portForwardRepository = PortForwardRepository(db.portForwardDao()),
            knownHostDao = db.knownHostDao(),
            identityDao = db.identityDao(),
            authDao = db.authDao(),
            db = db,
            secretsStore = secrets,
            appSettings = AppSettings(app),
        )
        val dir = File(app.cacheDir, "sync-test-$tag-${System.nanoTime()}").apply { mkdirs() }
        val conflictsDir get() = File(dir, "sync-conflicts")
        private val prefs = app.getSharedPreferences("sync-test-$tag-${System.nanoTime()}", Context.MODE_PRIVATE)
        val sync = SyncManager(bm, secrets, SyncStorage(prefs, File(dir, "sync-base.enc")))

        suspend fun addHost(name: String, host: String = "10.0.0.1") {
            repo.saveConnection(
                ConnectionInput(name = name, host = host, username = "root", authType = AuthType.PASSWORD, secret = "pw")
            )
        }

        suspend fun hosts(): List<String> =
            repo.observeConnections().first().map { it.connection.name }.sorted()

        suspend fun connectionId(name: String): Long =
            repo.observeConnections().first().first { it.connection.name == name }.connection.id

        suspend fun setHost(name: String, host: String) {
            val c = repo.observeConnections().first().first { it.connection.name == name }.connection
            db.connectionDao().update(c.copy(host = host))
        }

        suspend fun hostOf(name: String): String =
            repo.observeConnections().first().first { it.connection.name == name }.connection.host

        suspend fun deleteHost(name: String) = repo.deleteConnection(connectionId(name))

        suspend fun configure(url: String) = sync.configure(url, davUser, davPass, syncPass)
    }

    private fun serverPayload(store: SharedStore, pass: String = syncPass): SyncPayload =
        SyncCodec.decode(String(PassphraseCrypto.decrypt(pass, String(store.bytes!!, Charsets.UTF_8)), Charsets.UTF_8))

    @Test
    fun two_devices_sync_edits_both_ways_and_server_only_has_ciphertext() = runBlocking {
        val store = SharedStore()
        val server = MiniWebDav(user = davUser, pass = davPass, store = store)
        try {
            val a = Device("A")
            val b = Device("B")
            a.addHost("vps1", "10.0.0.1")
            a.configure(server.url)
            assertEquals(SyncOutcome.Uploaded, a.sync.sync())

            // 服务器上只有密文：原始字节不含主机名 / IP 明文
            val raw = String(store.bytes!!, Charsets.UTF_8)
            assertFalse(raw.contains("vps1"))
            assertFalse(raw.contains("10.0.0.1"))
            // 用同步密码能解出明文（证明是端到端加密，不是乱码）
            assertTrue(serverPayload(store).data.connections.any { it.name == "vps1" })
            // 错误的同步密码解不开
            assertFalse(runCatching { PassphraseCrypto.decrypt("wrong-pass", raw) }.isSuccess)

            // 设备 B 首次同步 → 拉取 A 的数据
            b.configure(server.url)
            assertEquals(SyncOutcome.Downloaded, b.sync.sync())
            assertEquals(listOf("vps1"), b.hosts())

            // B 改一处 + 加一台，同步 → A 拉下来看到
            b.setHost("vps1", "10.0.0.2")
            b.addHost("vps2", "10.0.0.3")
            assertEquals(SyncOutcome.Uploaded, b.sync.sync())
            assertEquals(SyncOutcome.Downloaded, a.sync.sync())
            assertEquals(listOf("vps1", "vps2"), a.hosts())
            assertEquals("10.0.0.2", a.hostOf("vps1"))
            assertEquals("10.0.0.3", a.hostOf("vps2"))

            // 再同步一次 = 无变化（不会重复上传）
            val putsBefore = store.puts
            assertEquals(SyncOutcome.NoChange, a.sync.sync())
            assertEquals(SyncOutcome.NoChange, b.sync.sync())
            assertEquals(putsBefore, store.puts)
        } finally {
            server.close()
        }
    }

    @Test
    fun delete_on_one_device_is_not_resurrected_by_the_other() = runBlocking {
        val store = SharedStore()
        val server = MiniWebDav(user = davUser, pass = davPass, store = store)
        try {
            val a = Device("A")
            val b = Device("B")
            a.addHost("host-alpha")
            a.addHost("host-beta")
            a.configure(server.url)
            a.sync.sync()
            b.configure(server.url)
            b.sync.sync()
            assertEquals(listOf("host-alpha", "host-beta"), b.hosts())

            // A 删除 h1 并同步 → 载荷里带墓碑
            a.deleteHost("host-alpha")
            assertEquals(SyncOutcome.Uploaded, a.sync.sync())
            val uploaded = serverPayload(store)
            assertTrue(uploaded.tombstones.any { it.kind == SyncKinds.CONNECTION && it.key == "host-alpha" })
            assertFalse(uploaded.data.connections.any { it.name == "host-alpha" })

            // B 同步 → h1 也被删（不会复活）
            assertEquals(SyncOutcome.Downloaded, b.sync.sync())
            assertEquals(listOf("host-beta"), b.hosts())

            // B 之后又加了 h3；A 同步后仍没有 h1
            b.addHost("host-gamma")
            assertEquals(SyncOutcome.Uploaded, b.sync.sync())
            a.sync.sync()
            assertEquals(listOf("host-beta", "host-gamma"), a.hosts())
            assertFalse(a.hosts().contains("host-alpha"))

            // 服务器上依旧没有明文
            assertFalse(String(store.bytes!!, Charsets.UTF_8).contains("host-beta"))
        } finally {
            server.close()
        }
    }

    @Test
    fun conflict_requires_choice_keep_both_saves_copy_and_can_restore() = runBlocking {
        val store = SharedStore()
        val server = MiniWebDav(user = davUser, pass = davPass, store = store)
        try {
            val a = Device("A")
            val b = Device("B")
            a.addHost("vps1", "10.0.0.1")
            a.configure(server.url)
            a.sync.sync()
            b.configure(server.url)
            b.sync.sync()

            // A 改 IP 并同步
            a.setHost("vps1", "10.0.0.2")
            assertEquals(SyncOutcome.Uploaded, a.sync.sync())
            // B 同时改同一台（离线改的）→ 冲突，不静默覆盖
            b.setHost("vps1", "10.0.0.3")
            val out = b.sync.sync()
            assertTrue(out is SyncOutcome.Conflict)
            assertEquals(1, (out as SyncOutcome.Conflict).conflicts.size)
            assertEquals("vps1", out.conflicts[0].key)
            // B 本地没被改；服务器也还是 A 的版本
            assertEquals("10.0.0.3", b.hostOf("vps1"))
            assertEquals("10.0.0.2", serverPayload(store).data.connections.single().host)
            assertEquals(SyncState.CONFLICT, b.sync.status.value.state)
            assertEquals(1, b.sync.status.value.conflictCount)

            // 保留两份：本地快照另存加密副本，本机改用远程版本
            assertEquals(SyncOutcome.Downloaded, b.sync.resolveKeepBoth())
            val copies = b.sync.listConflictCopies()
            assertEquals(1, copies.size)
            assertEquals("10.0.0.2", b.hostOf("vps1"))
            assertEquals("10.0.0.2", serverPayload(store).data.connections.single().host)
            // 副本文件也是密文（不含明文 IP）
            val copyRaw = File(b.conflictsDir, copies[0].name).readText()
            assertFalse(copyRaw.contains("10.0.0.3"))
            assertTrue(copyRaw.isNotBlank())
            // 再同步 = 无变化（conflict 已解决）
            assertEquals(SyncOutcome.NoChange, b.sync.sync())

            // 恢复本地副本 → 本机回到 B 的版本，下次同步上传
            assertTrue(b.sync.restoreConflictCopy(copies[0].name))
            assertEquals("10.0.0.3", b.hostOf("vps1"))
            assertEquals(SyncOutcome.Uploaded, b.sync.sync())
            assertEquals("10.0.0.3", serverPayload(store).data.connections.single().host)
            // A 拉到 B 的版本
            a.sync.sync()
            assertEquals("10.0.0.3", a.hostOf("vps1"))
        } finally {
            server.close()
        }
    }

    @Test
    fun conflict_local_wins_overwrites_server() = runBlocking {
        val store = SharedStore()
        val server = MiniWebDav(user = davUser, pass = davPass, store = store)
        try {
            val a = Device("A")
            val b = Device("B")
            a.addHost("vps1", "10.0.0.1")
            a.configure(server.url)
            a.sync.sync()
            b.configure(server.url)
            b.sync.sync()

            a.setHost("vps1", "10.0.0.2")
            a.sync.sync()
            b.setHost("vps1", "10.0.0.3")
            assertTrue(b.sync.sync() is SyncOutcome.Conflict)

            assertEquals(SyncOutcome.Uploaded, b.sync.resolveLocalWins())
            assertEquals("10.0.0.3", serverPayload(store).data.connections.single().host)
            assertEquals(SyncState.OK, b.sync.status.value.state)
            a.sync.sync()
            assertEquals("10.0.0.3", a.hostOf("vps1"))
        } finally {
            server.close()
        }
    }

    @Test
    fun offline_is_quiet_marks_pending_and_catches_up_when_back() = runBlocking {
        val store = SharedStore()
        var server = MiniWebDav(user = davUser, pass = davPass, store = store)
        try {
            val a = Device("A")
            a.addHost("h1")
            a.configure(server.url)
            assertEquals(SyncOutcome.Uploaded, a.sync.sync())
            val port = server.actualPort
            server.close()
            Thread.sleep(150)

            a.addHost("h2")
            val out = a.sync.sync()
            assertEquals(SyncOutcome.Offline, out)
            assertEquals(SyncState.OFFLINE, a.sync.status.value.state)
            assertTrue(a.sync.status.value.pending)

            // 网络恢复（同一端口重新起来，保留原密文）→ 补同步成功
            server = MiniWebDav(port = port, user = davUser, pass = davPass, store = store)
            assertEquals(SyncOutcome.Uploaded, a.sync.sync())
            assertEquals(SyncState.OK, a.sync.status.value.state)
            assertFalse(a.sync.status.value.pending)
            val payload = serverPayload(store)
            assertEquals(setOf("h1", "h2"), payload.data.connections.map { it.name }.toSet())
        } finally {
            server.close()
        }
    }

    @Test
    fun unconfigured_sync_is_noop() = runBlocking {
        val a = Device("A")
        assertEquals(SyncOutcome.NotConfigured, a.sync.sync())
    }
}
