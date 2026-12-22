package com.pocketssh.ssh

import org.apache.sshd.server.Environment
import org.apache.sshd.server.ExitCallback
import org.apache.sshd.server.SshServer
import org.apache.sshd.server.auth.keyboard.DefaultKeyboardInteractiveAuthenticator
import org.apache.sshd.server.auth.password.PasswordAuthenticator
import org.apache.sshd.server.auth.pubkey.PublickeyAuthenticator
import org.apache.sshd.server.channel.ChannelSession
import org.apache.sshd.server.command.Command
import org.apache.sshd.server.forward.AcceptAllForwardingFilter
import org.apache.sshd.server.keyprovider.SimpleGeneratorHostKeyProvider
import org.apache.sshd.server.shell.ShellFactory
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.BufferedReader
import java.io.InputStream
import java.io.InputStreamReader
import java.io.OutputStream
import java.net.ServerSocket
import java.nio.file.Files
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/** M3 integration tests: private-key, keyboard-interactive, and ProxyJump chain. */
class AuthAndJumpIntegrationTest {

    private val servers = mutableListOf<SshServer>()

    private fun newServer(
        passwordAuth: Pair<String, String>? = null,
        acceptAnyPubkey: Boolean = false,
        allowForwarding: Boolean = false,
    ): SshServer {
        val s = SshServer.setUpDefaultServer()
        s.host = "127.0.0.1"
        s.port = ServerSocket(0).use { it.localPort }
        s.keyPairProvider = SimpleGeneratorHostKeyProvider(Files.createTempFile("hk", ".ser"))
            .apply { algorithm = "RSA" }
        if (passwordAuth != null) {
            val (u, p) = passwordAuth
            s.passwordAuthenticator = PasswordAuthenticator { username, password, _ ->
                username == u && password == p
            }
            s.keyboardInteractiveAuthenticator = DefaultKeyboardInteractiveAuthenticator.INSTANCE
        }
        if (acceptAnyPubkey) {
            s.publickeyAuthenticator = PublickeyAuthenticator { username, _, _ -> username == "tester" }
        }
        if (allowForwarding) {
            s.forwardingFilter = AcceptAllForwardingFilter.INSTANCE
        }
        s.shellFactory = ShellFactory { EchoCommand() }
        s.start()
        servers.add(s)
        return s
    }

    @After
    fun tearDown() {
        servers.forEach { runCatching { it.stop(true) } }
        servers.clear()
    }

    @Test
    fun private_key_auth_connects() {
        val server = newServer(acceptAnyPubkey = true)
        val key = KeyGen.generate(KeyGen.KeyType.ED25519)
        val latch = CountDownLatch(1)
        val out = StringBuilder()
        val handle = JschEngine().open(
            SshConnectConfig(
                host = "127.0.0.1", port = server.port, username = "tester",
                auth = SshAuth.PrivateKey(key.privateKeyPem),
            ),
            { true },
            { b -> out.append(String(b, Charsets.UTF_8)); if (out.contains("ECHO:pk")) latch.countDown() },
            {},
        )
        try {
            handle.write("pk\n".toByteArray())
            assertTrue("expected echo over private-key auth; got: $out", latch.await(10, TimeUnit.SECONDS))
        } finally {
            handle.close()
        }
    }

    @Test
    fun keyboard_interactive_connects() {
        val server = newServer(passwordAuth = "tester" to "secret")
        val latch = CountDownLatch(1)
        val out = StringBuilder()
        val handle = JschEngine().open(
            SshConnectConfig(
                host = "127.0.0.1", port = server.port, username = "tester",
                auth = SshAuth.KeyboardInteractive("secret"),
            ),
            { true },
            { b -> out.append(String(b, Charsets.UTF_8)); if (out.contains("ECHO:ki")) latch.countDown() },
            {},
        )
        try {
            handle.write("ki\n".toByteArray())
            assertTrue("expected echo over keyboard-interactive; got: $out", latch.await(10, TimeUnit.SECONDS))
        } finally {
            handle.close()
        }
    }

    @Test
    fun proxyjump_chain_connects_through_jump_host() {
        val jump = newServer(passwordAuth = "jumpuser" to "jumppass", allowForwarding = true)
        val target = newServer(passwordAuth = "tester" to "secret")
        val latch = CountDownLatch(1)
        val out = StringBuilder()
        val handle = JschEngine().open(
            SshConnectConfig(
                host = "127.0.0.1", port = target.port, username = "tester",
                auth = SshAuth.Password("secret"),
                jumpChain = listOf(
                    SshJumpHop(
                        host = "127.0.0.1", port = jump.port, username = "jumpuser",
                        auth = SshAuth.Password("jumppass"),
                    )
                ),
            ),
            { true },
            { b -> out.append(String(b, Charsets.UTF_8)); if (out.contains("ECHO:jump")) latch.countDown() },
            {},
        )
        try {
            handle.write("jump\n".toByteArray())
            assertTrue("expected echo through jump host; got: $out", latch.await(10, TimeUnit.SECONDS))
        } finally {
            handle.close()
        }
    }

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
