package com.yuy.ssh.ssh

import org.apache.sshd.common.file.virtualfs.VirtualFileSystemFactory
import org.apache.sshd.server.SshServer
import org.apache.sshd.server.auth.password.PasswordAuthenticator
import org.apache.sshd.server.keyprovider.SimpleGeneratorHostKeyProvider
import org.apache.sshd.sftp.server.SftpSubsystemFactory
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.net.ServerSocket
import java.nio.file.Files
import java.nio.file.Path

/** Phase 1: dedicated SFTP session over its own SSH connection (in-process MINA SSHD). */
class SftpSessionIntegrationTest {

    private val servers = mutableListOf<SshServer>()
    private lateinit var rootDir: Path

    private fun newServer(withSftp: Boolean): SshServer {
        val s = SshServer.setUpDefaultServer()
        s.host = "127.0.0.1"
        s.port = ServerSocket(0).use { it.localPort }
        s.keyPairProvider = SimpleGeneratorHostKeyProvider(Files.createTempFile("hk", ".ser"))
            .apply { algorithm = "RSA" }
        s.passwordAuthenticator = PasswordAuthenticator { u, p, _ -> u == "tester" && p == "secret" }
        if (withSftp) s.subsystemFactories = listOf(SftpSubsystemFactory())
        s.fileSystemFactory = VirtualFileSystemFactory(rootDir)
        s.start()
        servers.add(s)
        return s
    }

    private fun open(server: SshServer): SftpSession = JschEngine().openSftp(
        SshConnectConfig(
            host = "127.0.0.1",
            port = server.port,
            username = "tester",
            auth = SshAuth.Password("secret"),
        ),
        HostKeyVerifier { true },
    )

    @After
    fun tearDown() {
        servers.forEach { runCatching { it.stop(true) } }
        servers.clear()
    }

    @Test
    fun home_list_mkdir_rename_chmod_delete() {
        rootDir = Files.createTempDirectory("yuy-sftp")
        val server = newServer(withSftp = true)
        val sftp = open(server)
        try {
            // home = realpath(".") on the virtual FS root
            assertTrue(sftp.home.startsWith("/"))
            assertEquals(sftp.home, sftp.realpath("."))

            // upload + list + stat
            val helloBytes = "hi 你好".toByteArray()
            sftp.upload("/hello.txt", ByteArrayInputStream(helloBytes), helloBytes.size.toLong()) { _, _ -> true }
            val listed = sftp.list("/")
            val e = listed.first { it.name == "hello.txt" }
            assertFalse(e.isDir)
            assertTrue(e.size > 0)
            assertTrue(e.permissions != 0)

            val st = sftp.stat("/hello.txt")
            assertEquals(e.size, st.size)

            // mkdir + rename + chmod + delete
            sftp.mkdir("/sub")
            assertTrue(sftp.list("/").any { it.name == "sub" && it.isDir })
            sftp.rename("/hello.txt", "/hello2.txt")
            assertTrue(sftp.list("/").any { it.name == "hello2.txt" })
            sftp.chmod("/hello2.txt", 0x1A0) // 0640
            assertEquals(0x1A0, sftp.stat("/hello2.txt").permissions and 0x1FF)
            sftp.delete("/hello2.txt")
            sftp.delete("/sub")
            assertTrue(sftp.list("/").none { it.name == "hello2.txt" || it.name == "sub" })
        } finally {
            sftp.close()
        }
    }

    @Test
    fun chinese_filename_roundtrip() {
        rootDir = Files.createTempDirectory("yuy-sftp")
        val server = newServer(withSftp = true)
        val sftp = open(server)
        try {
            val cnBytes = "内容".toByteArray()
            sftp.upload("/测试 文件.txt", ByteArrayInputStream(cnBytes), cnBytes.size.toLong()) { _, _ -> true }
            assertTrue(sftp.list("/").any { it.name == "测试 文件.txt" })
        } finally {
            sftp.close()
        }
    }

    @Test
    fun symlink_follows_target_to_decide_dir() {
        rootDir = Files.createTempDirectory("yuy-sftp")
        Files.writeString(rootDir.resolve("t.txt"), "x")
        Files.createDirectory(rootDir.resolve("realdir"))
        Files.createSymbolicLink(rootDir.resolve("link.txt"), rootDir.resolve("t.txt"))
        Files.createSymbolicLink(rootDir.resolve("linkdir"), rootDir.resolve("realdir"))
        val server = newServer(withSftp = true)
        val sftp = open(server)
        try {
            val list = sftp.list("/")
            val linkFile = list.first { it.name == "link.txt" }
            assertTrue(linkFile.isSymlink)
            assertFalse("symlink to file should not be dir", linkFile.isDir)

            val linkDir = list.first { it.name == "linkdir" }
            assertTrue(linkDir.isSymlink)
            assertTrue("symlink to dir should be dir", linkDir.isDir)
        } finally {
            sftp.close()
        }
    }

    @Test
    fun streaming_large_file_roundtrip() {
        rootDir = Files.createTempDirectory("yuy-sftp")
        val server = newServer(withSftp = true)
        val sftp = open(server)
        try {
            val size = 8 * 1024 * 1024
            val data = ByteArray(size) { (it % 251).toByte() }
            var uploadSeen = 0L
            sftp.upload("/big.bin", ByteArrayInputStream(data), size.toLong()) { done, _ ->
                uploadSeen = done
                true
            }
            assertEquals(size.toLong(), sftp.stat("/big.bin").size)
            assertEquals(size.toLong(), uploadSeen)

            val out = ByteArrayOutputStream()
            var downloadSeen = 0L
            sftp.download("/big.bin", out) { done, _ ->
                downloadSeen = done
                true
            }
            assertEquals(size.toLong(), downloadSeen)
            assertArrayEquals(data, out.toByteArray())
        } finally {
            sftp.close()
        }
    }

    @Test
    fun cancel_download_throws_cancelled() {
        rootDir = Files.createTempDirectory("yuy-sftp")
        val server = newServer(withSftp = true)
        val sftp = open(server)
        try {
            val data = ByteArray(256 * 1024) { 1 }
            sftp.upload("/c.bin", ByteArrayInputStream(data), data.size.toLong()) { _, _ -> true }
            var thrown: Throwable? = null
            try {
                sftp.download("/c.bin", ByteArrayOutputStream()) { _, _ -> false }
            } catch (e: Throwable) {
                thrown = e
            }
            assertTrue("expected cancel", thrown is SftpCancelledException)
        } finally {
            sftp.close()
        }
    }

    @Test
    fun permission_denied_is_classified() {
        rootDir = Files.createTempDirectory("yuy-sftp")
        val server = newServer(withSftp = true)
        val sftp = open(server)
        try {
            sftp.upload("/locked.txt", ByteArrayInputStream("x".toByteArray()), 1) { _, _ -> true }
            sftp.chmod("/locked.txt", 0x000)
            var thrown: SftpException? = null
            try {
                sftp.download("/locked.txt", ByteArrayOutputStream()) { _, _ -> true }
            } catch (e: Throwable) {
                thrown = e as? SftpException
            }
            assertEquals(SftpErrorKind.PERMISSION_DENIED, thrown?.kind)
        } finally {
            sftp.close()
        }
    }

    @Test
    fun no_sftp_subsystem_is_classified() {
        rootDir = Files.createTempDirectory("yuy-sftp-nosftp")
        val server = newServer(withSftp = false)
        var thrown: SftpException? = null
        try {
            val sftp = open(server)
            sftp.close()
        } catch (e: Throwable) {
            thrown = e as? SftpException
        }
        assertEquals(SftpErrorKind.NO_SUBSYSTEM, thrown?.kind)
    }

    @Test
    fun operation_after_close_is_classified() {
        rootDir = Files.createTempDirectory("yuy-sftp")
        val server = newServer(withSftp = true)
        val sftp = open(server)
        sftp.close()
        var thrown: Throwable? = null
        try {
            sftp.list("/")
        } catch (e: Throwable) {
            thrown = e
        }
        assertTrue("expected SftpException, got $thrown", thrown is SftpException)
    }
}
