package com.pocketssh.ssh

import com.jcraft.jsch.ChannelDirectTCPIP
import com.jcraft.jsch.JSch
import com.jcraft.jsch.Proxy
import com.jcraft.jsch.Session
import com.jcraft.jsch.SocketFactory
import java.io.InputStream
import java.io.OutputStream
import java.net.Socket

/**
 * JSch [Proxy] backed by a `direct-tcpip` channel on an already-connected
 * session — this is how a ProxyJump hop is implemented: the next session's
 * transport is tunnelled through the previous hop.
 */
class ChannelProxy(private val upstream: Session) : Proxy {

    private var channel: ChannelDirectTCPIP? = null

    override fun connect(socketFactory: SocketFactory?, host: String, port: Int, timeout: Int) {
        val ch = upstream.openChannel("direct-tcpip") as ChannelDirectTCPIP
        ch.setHost(host)
        ch.setPort(port)
        ch.connect(if (timeout > 0) timeout else 10_000)
        channel = ch
    }

    override fun getInputStream(): InputStream =
        channel?.inputStream ?: error("jump channel not connected")

    override fun getOutputStream(): OutputStream =
        channel?.outputStream ?: error("jump channel not connected")

    override fun getSocket(): Socket? = null

    override fun close() {
        runCatching { channel?.disconnect() }
        channel = null
    }
}
