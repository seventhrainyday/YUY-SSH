package com.yuy.ssh.ssh

import java.security.MessageDigest
import java.util.Base64

/** 解析出的 OpenSSH 证书（*-cert.pub）信息。 */
data class SshCertInfo(
    val keyType: String,
    val keyId: String,
    val principals: List<String>,
    val validAfter: Long,
    val validBefore: Long,
    val fingerprint: String,
)

/**
 * 6A：OpenSSH 证书（`ssh-ed25519-cert-v01@openssh.com AAA... comment`）的最小解析器。
 * 只读 common part（key id / principals / 有效期），用于证书列表与过期提醒。
 */
object SshCert {
    fun parse(line: String): SshCertInfo? {
        val parts = line.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
        val idx = parts.indexOfFirst { it.contains("-cert-v01@openssh.com") }
        if (idx < 0 || idx + 1 >= parts.size) return null
        val blob = runCatching { Base64.getDecoder().decode(parts[idx + 1]) }.getOrNull() ?: return null
        val r = Reader(blob)
        val type = runCatching { r.string() }.getOrNull() ?: return null
        val base = type.removeSuffix("-cert-v01@openssh.com")
        if (base == type) return null
        runCatching {
            r.string() // nonce
            when {
                base == "ssh-ed25519" -> r.string()
                base == "ssh-rsa" -> {
                    r.string(); r.string()
                }
                base == "ssh-dss" -> {
                    r.string(); r.string(); r.string(); r.string()
                }
                base.startsWith("ecdsa-sha2-") -> {
                    r.string(); r.string()
                }
                else -> return null
            }
            r.uint64() // serial
            r.uint32() // type
            val keyId = r.string()
            val principalsBlob = r.bytes()
            val principals = parseStringList(principalsBlob)
            val validAfter = r.uint64()
            val validBefore = r.uint64()
            val fp = "SHA256:" + Base64.getEncoder().withoutPadding()
                .encodeToString(MessageDigest.getInstance("SHA-256").digest(blob))
            return SshCertInfo(base, keyId, principals, validAfter, validBefore, fp)
        }.onFailure { }
        return null
    }

    private fun parseStringList(b: ByteArray): List<String> {
        val r = Reader(b)
        val out = ArrayList<String>()
        while (r.remaining() > 0) {
            val s = runCatching { r.string() }.getOrNull() ?: break
            out += s
        }
        return out
    }

    private class Reader(private val b: ByteArray) {
        private var p = 0
        fun remaining() = b.size - p
        fun bytes(): ByteArray {
            val len = uint32()
            if (len < 0 || p + len > b.size) throw IllegalArgumentException("bad length")
            val out = b.copyOfRange(p, p + len)
            p += len
            return out
        }
        fun string(): String = String(bytes(), Charsets.UTF_8)
        fun uint32(): Int {
            if (p + 4 > b.size) throw IllegalArgumentException("eof")
            val v = ((b[p].toInt() and 0xff) shl 24) or ((b[p + 1].toInt() and 0xff) shl 16) or
                ((b[p + 2].toInt() and 0xff) shl 8) or (b[p + 3].toInt() and 0xff)
            p += 4
            return v
        }
        fun uint64(): Long {
            val hi = uint32().toLong() and 0xffffffffL
            val lo = uint32().toLong() and 0xffffffffL
            return (hi shl 32) or lo
        }
    }
}
