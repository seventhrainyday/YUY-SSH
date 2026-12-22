package com.pocketssh.ssh

import org.apache.sshd.server.Environment
import org.apache.sshd.server.ExitCallback
import org.apache.sshd.server.SshServer
import org.apache.sshd.server.channel.ChannelSession
import org.apache.sshd.server.command.Command
import org.apache.sshd.server.keyprovider.SimpleGeneratorHostKeyProvider
import org.apache.sshd.server.shell.ShellFactory
import org.junit.After
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.BufferedReader
import java.io.InputStream
import java.io.InputStreamReader
import java.io.OutputStream
import java.net.ServerSocket
import java.nio.file.Files
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * End-to-end test of [JschEngine] against an in-process Apache MINA SSHD server.
 * Runs on the plain JVM (JSch is pure Java) — a proxy for on-device verification.
 */
class JschEngineIntegrationTest {

    private lateinit var server: SshServer
    private var port: Int = 0

    @Before
    fun setUp() {
        server = SshServer.setUpDefaultServer()
        server.host = "127.0.0.1"
        server.port = ServerSocket(0).use { it.localPort }
        server.keyPairProvider = SimpleGeneratorHostKeyProvider(
            Files.createTempFile("pocketssh-hostkey", ".ser")
        ).apply { algorithm = "RSA" }
        server.passwordAuthenticator = org.apache.sshd.server.auth.password.PasswordAuthenticator { username, password, _ ->
            username == "tester" && password == "secret"
        }
        server.shellFactory = ShellFactory { EchoCommand() }
        server.start()
        port = server.port
    }

    @After
    fun tearDown() {
        server.stop(true)
    }

    private fun config(password: String) = SshConnectConfig(
        host = "127.0.0.1",
        port = port,
        username = "tester",
        auth = SshAuth.Password(password),
        connectTimeoutMs = 10_000,
    )

    @Test
    fun connects_authenticates_streams_output_and_captures_hostkey() {
        val engine = JschEngine()
        var seen: HostKeyInfo? = null
        val output = StringBuilder()
        val latch = CountDownLatch(1)

        val handle = engine.open(
            config = config("secret"),
            verifier = { info -> seen = info; true },
            onOutput = { bytes ->
                output.append(String(bytes, Charsets.UTF_8))
                if (output.contains("ECHO:hello")) latch.countDown()
            },
            onDisconnected = {},
        )
        try {
            assertNotNull("host key should be captured during handshake", seen)
            assertTrue(seen!!.sha256Fingerprint.startsWith("SHA256:"))
            assertTrue("expected RSA key type, got ${seen!!.keyType}", seen!!.keyType.contains("rsa"))
            assertTrue("session should be connected", handle.connected)

            handle.write("hello\n".toByteArray())
            assertTrue("timed out waiting for echo; got: $output", latch.await(10, TimeUnit.SECONDS))
        } finally {
            handle.close()
        }
    }

    @Test
    fun wrong_password_fails() {
        val engine = JschEngine()
        var thrown: Throwable? = null
        try {
            engine.open(config("wrong"), { true }, {}, {}).close()
        } catch (t: Throwable) {
            thrown = t
        }
        assertNotNull("expected authentication failure", thrown)
    }

    @Test
    fun rejecting_host_key_aborts_connect() {
        val engine = JschEngine()
        var thrown: Throwable? = null
        try {
            engine.open(config("secret"), { false }, {}, {}).close()
        } catch (t: Throwable) {
            thrown = t
        }
        assertNotNull("expected host key rejection to abort connect", thrown)
    }

    /** Minimal shell that echoes each input line back with a prefix. */
    private class EchoCommand : Command {
        private var input: InputStream? = null
        private var output: OutputStream? = null
        private var exit: ExitCallback? = null
        private var worker: Thread? = null

        override fun setInputStream(`in`: InputStream) { input = `in` }
        override fun setOutputStream(out: OutputStream) { output = out }
        override fun setErrorStream(err: OutputStream) {}
        override fun setExitCallback(callback: ExitCallback) { exit = callback }
        override fun start(channel: ChannelSession, env: Environment) {
            worker = Thread {
                try {
                    val reader = BufferedReader(InputStreamReader(input, Charsets.UTF_8))
                    while (true) {
                        val line = reader.readLine() ?: break
                        output?.write("ECHO:$line\r\n".toByteArray())
                        output?.flush()
                        if (line.trim() == "exit") break
                    }
                } catch (_: Exception) {
                }
                exit?.onExit(0)
            }.also { it.isDaemon = true; it.start() }
        }

        override fun destroy(channel: ChannelSession) { worker?.interrupt() }
    }
}
