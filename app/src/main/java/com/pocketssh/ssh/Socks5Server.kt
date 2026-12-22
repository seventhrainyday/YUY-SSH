package com.pocketssh.ssh

import com.jcraft.jsch.ChannelDirectTCPIP
import java.io.Closeable
import java.io.InputStream
import java.io.OutputStream
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket

/**
 * Minimal SOCKS5 server (CONNECT, no-auth) that opens a `direct-tcpip` channel
 * on the SSH session for each client request. Used to implement dynamic port
 * forwarding (JSch has no built-in SOCKS server).
 */
class Socks5Server(
    private val bindHost: String,
    private val bindPort: Int,
    private val openChannel: (host: String, port: Int) -> ChannelDirectTCPIP,
) : Closeable {

    private val serverSocket = ServerSocket()
    @Volatile private var running = true

    fun start(): Int {
        serverSocket.reuseAddress = true
        serverSocket.bind(InetSocketAddress(bindHost, bindPort))
        Thread({ acceptLoop() }, "socks5-accept-$bindPort").apply { isDaemon = true; start() }
        return serverSocket.localPort
    }

    private fun acceptLoop() {
        while (running) {
            try {
                val client = serverSocket.accept()
                Thread({ handle(client) }, "socks5-client").apply { isDaemon = true; start() }
            } catch (_: Exception) {
                if (!running) break
            }
        }
    }

    private fun handle(client: Socket) {
        try {
            val inp = client.getInputStream()
            val out = client.getOutputStream()

            // greeting: VER, NMETHODS, METHODS...
            val ver = inp.read()
            val nmethods = inp.read()
            if (ver != 5 || nmethods < 0) {
                client.close(); return
            }
            readFully(inp, ByteArray(nmethods))
            out.write(byteArrayOf(5, 0)) // no auth
            out.flush()

            // request: VER, CMD, RSV, ATYP, DST.ADDR, DST.PORT
            val header = ByteArray(4)
            readFully(inp, header)
            if (header[0].toInt() != 5 || header[1].toInt() != 1) {
                out.write(byteArrayOf(5, 7, 0, 1, 0, 0, 0, 0, 0, 0)); out.flush()
                client.close(); return
            }
            val host: String = when (header[3].toInt()) {
                1 -> {
                    val a = ByteArray(4); readFully(inp, a)
                    InetAddress.getByAddress(a).hostAddress ?: ""
                }
                3 -> {
                    val len = inp.read(); val d = ByteArray(len); readFully(inp, d)
                    String(d, Charsets.US_ASCII)
                }
                4 -> {
                    val a = ByteArray(16); readFully(inp, a)
                    InetAddress.getByAddress(a).hostAddress ?: ""
                }
                else -> { client.close(); return }
            }
            val portBytes = ByteArray(2); readFully(inp, portBytes)
            val port = ((portBytes[0].toInt() and 0xFF) shl 8) or (portBytes[1].toInt() and 0xFF)

            val channel = try {
                openChannel(host, port)
            } catch (_: Exception) {
                out.write(byteArrayOf(5, 5, 0, 1, 0, 0, 0, 0, 0, 0)); out.flush()
                client.close(); return
            }
            out.write(byteArrayOf(5, 0, 0, 1, 0, 0, 0, 0, 0, 0)); out.flush()

            val c2s = Thread({ pipe(client.getInputStream(), channel.outputStream) }, "socks5-c2s")
            c2s.isDaemon = true
            val s2c = Thread({ pipe(channel.inputStream, client.outputStream) }, "socks5-s2c")
            s2c.isDaemon = true
            c2s.start(); s2c.start()
            c2s.join()
            s2c.join()
            runCatching { channel.disconnect() }
            runCatching { client.close() }
        } catch (_: Exception) {
            runCatching { client.close() }
        }
    }

    private fun pipe(from: InputStream, to: OutputStream) {
        try {
            val buf = ByteArray(8192)
            while (true) {
                val n = from.read(buf)
                if (n < 0) break
                if (n > 0) {
                    to.write(buf, 0, n)
                    to.flush()
                }
            }
        } catch (_: Exception) {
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

    override fun close() {
        running = false
        runCatching { serverSocket.close() }
    }
}
