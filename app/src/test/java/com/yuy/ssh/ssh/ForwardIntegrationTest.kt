package com.yuy.ssh.ssh

import org.apache.sshd.server.Environment
import org.apache.sshd.server.ExitCallback
import org.apache.sshd.server.SshServer
import org.apache.sshd.server.auth.password.PasswordAuthenticator
import org.apache.sshd.server.channel.ChannelSession
import org.apache.sshd.server.command.Command
import org.apache.sshd.server.forward.AcceptAllForwardingFilter
import org.apache.sshd.server.keyprovider.SimpleGeneratorHostKeyProvider
import org.apache.sshd.server.shell.ShellFactory
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.BufferedReader
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.InputStreamReader
import java.io.OutputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.nio.file.Files

/** M5: local and dynamic (SOCKS5) port forwarding over a real SSH session (in-process MINA SSHD). */
class ForwardIntegrationTest {

    private val servers = mutableListOf<SshServer>()
    private val echoServers = mutableListOf<EchoTcpServer>()

    private fun newSshServer(): SshServer {
        val s = SshServer.setUpDefaultServer()
        s.host = "127.0.0.1"
        s.port = ServerSocket(0).use { it.localPort }
        s.keyPairProvider = SimpleGeneratorHostKeyProvider(Files.createTempFile("hk", ".ser"))
            .apply { algorithm = "RSA" }
        s.passwordAuthenticator = PasswordAuthenticator { u, p, _ -> u == "tester" && p == "secret" }
        s.forwardingFilter = AcceptAllForwardingFilter.INSTANCE
        s.shellFactory = ShellFactory { NoopCommand() }
        s.start()
        servers.add(s)
        return s
    }

    private fun newEchoServer(): EchoTcpServer = EchoTcpServer().also { it.start(); echoServers.add(it) }

    @After
    fun tearDown() {
        servers.forEach { runCatching { it.stop(true) } }
        servers.clear()
        echoServers.forEach { runCatching { it.close() } }
        echoServers.clear()
    }

    @Test
    fun local_port_forward_relays_through_ssh() {
        val ssh = newSshServer()
        val echo = newEchoServer()
        val handle = JschEngine().open(
            SshConnectConfig(host = "127.0.0.1", port = ssh.port, username = "tester", auth = SshAuth.Password("secret")),
            { true }, {}, {},
        )
        try {
            val localPort = handle.startLocalForward("127.0.0.1", 0, "127.0.0.1", echo.port)
            assertTrue("local port should be bound", localPort > 0)

            Socket("127.0.0.1", localPort).use { client ->
                client.soTimeout = 5000
                client.getOutputStream().write("ping".toByteArray())
                client.getOutputStream().flush()
                val buf = ByteArray(4)
                readFully(client.getInputStream(), buf)
                assertEquals("ping", String(buf))
            }
        } finally {
            handle.close()
        }
    }

    @Test
    fun dynamic_socks5_forward_relays_through_ssh() {
        val ssh = newSshServer()
        val echo = newEchoServer()
        val handle = JschEngine().open(
            SshConnectConfig(host = "127.0.0.1", port = ssh.port, username = "tester", auth = SshAuth.Password("secret")),
            { true }, {}, {},
        )
        try {
            val socksPort = handle.startDynamicForward("127.0.0.1", 0)
            assertTrue("socks port should be bound", socksPort > 0)

            Socket("127.0.0.1", socksPort).use { s ->
                // 负载高时（并行 gradle/设备）5s 偶发超时，放宽到 15s
                s.soTimeout = 15000
                val out = s.getOutputStream()
                val inp = s.getInputStream()

                // SOCKS5 greeting, no-auth
                out.write(byteArrayOf(5, 1, 0)); out.flush()
                val greeting = ByteArray(2); readFully(inp, greeting)
                assertEquals(5, greeting[0].toInt())
                assertEquals(0, greeting[1].toInt())

                // CONNECT to 127.0.0.1:echo.port (ATYP = IPv4)
                val req = ByteArrayOutputStream()
                req.write(byteArrayOf(5, 1, 0, 1, 127, 0, 0, 1))
                req.write((echo.port shr 8) and 0xFF)
                req.write(echo.port and 0xFF)
                out.write(req.toByteArray()); out.flush()

                val reply = ByteArray(10); readFully(inp, reply)
                assertEquals(0, reply[1].toInt()) // success

                out.write("pong".toByteArray()); out.flush()
                val buf = ByteArray(4); readFully(inp, buf)
                assertEquals("pong", String(buf))
            }
        } finally {
            handle.close()
        }
    }

    private fun readFully(inp: InputStream, buf: ByteArray) {
        var off = 0
        while (off < buf.size) {
            val n = inp.read(buf, off, buf.size - off)
            if (n < 0) throw java.io.EOFException()
            off += n
        }
    }

    private class EchoTcpServer {
        private val serverSocket = ServerSocket(0, 50, InetAddress.getByName("127.0.0.1"))
        @Volatile private var running = true
        val port: Int get() = serverSocket.localPort

        fun start() {
            Thread {
                while (running) {
                    try {
                        val client = serverSocket.accept()
                        Thread {
                            try {
                                val inp = client.getInputStream()
                                val out = client.getOutputStream()
                                val buf = ByteArray(1024)
                                while (true) {
                                    val n = inp.read(buf)
                                    if (n < 0) break
                                    out.write(buf, 0, n)
                                    out.flush()
                                }
                            } catch (_: Exception) {
                            } finally {
                                runCatching { client.close() }
                            }
                        }.apply { isDaemon = true; start() }
                    } catch (_: Exception) {
                        if (!running) break
                    }
                }
            }.apply { isDaemon = true; start() }
        }

        fun close() {
            running = false
            runCatching { serverSocket.close() }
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
