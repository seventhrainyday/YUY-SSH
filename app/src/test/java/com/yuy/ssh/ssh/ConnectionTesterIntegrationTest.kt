package com.yuy.ssh.ssh

import kotlinx.coroutines.runBlocking
import org.apache.sshd.server.Environment
import org.apache.sshd.server.ExitCallback
import org.apache.sshd.server.SshServer
import org.apache.sshd.server.channel.ChannelSession
import org.apache.sshd.server.command.Command
import org.apache.sshd.server.keyprovider.SimpleGeneratorHostKeyProvider
import org.apache.sshd.server.shell.ShellFactory
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.InputStream
import java.io.OutputStream
import java.net.ServerSocket
import java.nio.file.Files

/** Phased connection diagnostics against an in-process MINA SSHD server. */
class ConnectionTesterIntegrationTest {

    private lateinit var server: SshServer
    private var port = 0

    @Before
    fun setUp() {
        server = SshServer.setUpDefaultServer()
        server.host = "127.0.0.1"
        server.port = ServerSocket(0).use { it.localPort }
        server.keyPairProvider = SimpleGeneratorHostKeyProvider(Files.createTempFile("yuy-ct", ".ser"))
            .apply { algorithm = "RSA" }
        server.passwordAuthenticator = org.apache.sshd.server.auth.password.PasswordAuthenticator { u, p, _ ->
            u == "tester" && p == "secret"
        }
        server.shellFactory = ShellFactory { NoopCommand() }
        server.start()
        port = server.port
    }

    @After
    fun tearDown() {
        runCatching { server.stop(true) }
    }

    private fun cfg(pw: String, p: Int = port) = SshConnectConfig(
        host = "127.0.0.1",
        port = p,
        username = "tester",
        auth = SshAuth.Password(pw),
        connectTimeoutMs = 5_000,
    )

    @Test
    fun success_path_reports_all_steps_ok_in_order() = runBlocking {
        val r = ConnectionTester.test(cfg("secret"), timeoutMs = 5_000)
        assertTrue(r.success)
        assertEquals(
            listOf(TestStep.DNS, TestStep.TCP, TestStep.HANDSHAKE, TestStep.HOSTKEY, TestStep.AUTH),
            r.steps.map { it.step },
        )
        assertTrue(r.steps.all { it.ok })
        assertTrue(r.step(TestStep.HOSTKEY)?.detail?.contains("SHA256:") == true)
    }

    @Test
    fun changed_known_fingerprint_reports_指纹变更() = runBlocking {
        val r = ConnectionTester.test(cfg("secret"), knownFingerprint = "SHA256:not-the-same", timeoutMs = 5_000)
        assertFalse(r.success)
        val hk = r.step(TestStep.HOSTKEY)
        assertEquals(false, hk?.ok)
        assertEquals(true, hk?.detail?.contains("指纹变更") == true)
        assertEquals(null, r.step(TestStep.AUTH)) // stopped before auth
    }

    @Test
    fun wrong_password_marks_auth_failed_after_handshake() = runBlocking {
        val r = ConnectionTester.test(cfg("wrong"), timeoutMs = 5_000)
        assertFalse(r.success)
        assertTrue(r.step(TestStep.DNS)?.ok == true)
        assertTrue(r.step(TestStep.TCP)?.ok == true)
        assertTrue(r.step(TestStep.HANDSHAKE)?.ok == true)
        assertTrue(r.step(TestStep.HOSTKEY)?.ok == true)
        assertFalse(r.step(TestStep.AUTH)?.ok ?: true)
    }

    @Test
    fun closed_port_fails_at_tcp() = runBlocking {
        val p = ServerSocket(0).use { it.localPort }
        val r = ConnectionTester.test(cfg("secret", p), timeoutMs = 1_000)
        assertFalse(r.success)
        assertTrue(r.step(TestStep.DNS)?.ok == true)
        assertFalse(r.step(TestStep.TCP)?.ok ?: true)
    }

    @Test
    fun unresolvable_host_fails_at_dns() = runBlocking {
        val cfg = SshConnectConfig(
            host = "nonexistent.invalid",
            port = 22,
            username = "x",
            auth = SshAuth.Password("x"),
            connectTimeoutMs = 1_000,
        )
        val r = ConnectionTester.test(cfg, timeoutMs = 1_000)
        assertFalse(r.success)
        assertFalse(r.step(TestStep.DNS)?.ok ?: true)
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
