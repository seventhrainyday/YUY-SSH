package com.yuy.ssh.ssh

import org.apache.sshd.server.Environment
import org.apache.sshd.server.ExitCallback
import org.apache.sshd.server.SshServer
import org.apache.sshd.server.channel.ChannelSession
import org.apache.sshd.server.command.Command
import org.apache.sshd.server.command.CommandFactory
import org.apache.sshd.server.keyprovider.SimpleGeneratorHostKeyProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.InputStream
import java.io.OutputStream
import java.net.ServerSocket
import java.nio.file.Files

/** JschEngine.exec runs a command on an independent exec channel. */
class JschEngineExecIntegrationTest {

    private lateinit var server: SshServer
    private var port = 0

    @Before
    fun setUp() {
        server = SshServer.setUpDefaultServer()
        server.host = "127.0.0.1"
        server.port = ServerSocket(0).use { it.localPort }
        server.keyPairProvider = SimpleGeneratorHostKeyProvider(Files.createTempFile("hk-exec", ".ser"))
            .apply { algorithm = "RSA" }
        server.passwordAuthenticator = org.apache.sshd.server.auth.password.PasswordAuthenticator { u, p, _ ->
            u == "tester" && p == "secret"
        }
        server.commandFactory = CommandFactory { _, _ -> ReplyCommand("__OS Linux test\n__CORES 2\n") }
        server.start()
        port = server.port
    }

    @After
    fun tearDown() {
        runCatching { server.stop(true) }
    }

    @Test
    fun exec_returns_command_output() {
        val out = JschEngine().exec(
            config = SshConnectConfig(
                host = "127.0.0.1",
                port = port,
                username = "tester",
                auth = SshAuth.Password("secret"),
                connectTimeoutMs = 5_000,
            ),
            verifier = HostKeyVerifier { true },
            command = "uname -srm",
            timeoutMs = 5_000,
        )
        assertTrue(out.contains("__OS"))
        val stats = HostStats.parse(out)
        assertEquals("Linux test", stats.os)
        assertEquals(2, stats.cpuCores)
    }

    private class ReplyCommand(private val reply: String) : Command {
        private var out: OutputStream? = null
        private var exit: ExitCallback? = null
        override fun setInputStream(`in`: InputStream) {}
        override fun setOutputStream(o: OutputStream) { out = o }
        override fun setErrorStream(err: OutputStream) {}
        override fun setExitCallback(callback: ExitCallback) { exit = callback }
        override fun start(channel: ChannelSession, env: Environment) {
            Thread {
                runCatching {
                    out?.write(reply.toByteArray())
                    out?.flush()
                }
                runCatching { exit?.onExit(0) }
            }.start()
        }
        override fun destroy(channel: ChannelSession) {}
    }
}
