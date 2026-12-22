package com.pocketssh.ssh

import org.apache.sshd.common.file.virtualfs.VirtualFileSystemFactory
import org.apache.sshd.server.Environment
import org.apache.sshd.server.ExitCallback
import org.apache.sshd.server.SshServer
import org.apache.sshd.server.auth.password.PasswordAuthenticator
import org.apache.sshd.server.channel.ChannelSession
import org.apache.sshd.server.command.Command
import org.apache.sshd.server.keyprovider.SimpleGeneratorHostKeyProvider
import org.apache.sshd.server.shell.ShellFactory
import org.apache.sshd.sftp.server.SftpSubsystemFactory
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.InputStream
import java.io.OutputStream
import java.net.ServerSocket
import java.nio.file.Files
import java.nio.file.Path

/** M6: SFTP write/read/list/mkdir over an in-process MINA SSHD SFTP subsystem. */
class SftpIntegrationTest {

    private lateinit var server: SshServer
    private lateinit var rootDir: Path

    @Before
    fun setUp() {
        rootDir = Files.createTempDirectory("sftp-root")
        server = SshServer.setUpDefaultServer()
        server.host = "127.0.0.1"
        server.port = ServerSocket(0).use { it.localPort }
        server.keyPairProvider = SimpleGeneratorHostKeyProvider(Files.createTempFile("hk", ".ser"))
            .apply { algorithm = "RSA" }
        server.passwordAuthenticator = PasswordAuthenticator { u, p, _ -> u == "tester" && p == "secret" }
        server.subsystemFactories = listOf(SftpSubsystemFactory())
        server.fileSystemFactory = VirtualFileSystemFactory(rootDir)
        server.shellFactory = ShellFactory { NoopCommand() }
        server.start()
    }

    @After
    fun tearDown() {
        runCatching { server.stop(true) }
    }

    private fun open() = JschEngine().open(
        SshConnectConfig(host = "127.0.0.1", port = server.port, username = "tester", auth = SshAuth.Password("secret")),
        { true }, {}, {},
    )

    @Test
    fun sftp_write_read_list_mkdir() {
        val handle = open()
        try {
            handle.sftpWrite("/hello.txt", "hi sftp 中文".toByteArray())
            assertEquals("hi sftp 中文", String(handle.sftpRead("/hello.txt")))

            val list = handle.sftpList("/")
            assertTrue("listing should contain hello.txt", list.any { it.name == "hello.txt" && !it.isDir })

            handle.sftpMkdir("/sub")
            assertTrue("listing should contain sub dir", handle.sftpList("/").any { it.name == "sub" && it.isDir })

            handle.sftpRename("/hello.txt", "/hello2.txt")
            val names = handle.sftpList("/").map { it.name }
            assertTrue(names.contains("hello2.txt"))
            assertTrue(!names.contains("hello.txt"))

            handle.sftpDelete("/hello2.txt")
            assertTrue(handle.sftpList("/").none { it.name == "hello2.txt" })
        } finally {
            handle.close()
        }
    }

    private class NoopCommand : Command {
        private var exit: ExitCallback? = null
        override fun setInputStream(`in`: InputStream) {}
        override fun setOutputStream(out: OutputStream) {}
        override fun setErrorStream(err: OutputStream) {}
        override fun setExitCallback(callback: ExitCallback) { exit = callback }
        override fun start(channel: ChannelSession, env: Environment) {}
        override fun destroy(channel: ChannelSession) {}
    }
}
