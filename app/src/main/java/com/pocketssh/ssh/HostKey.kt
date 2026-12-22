package com.pocketssh.ssh

import java.security.MessageDigest
import java.util.Base64

/** Immutable info about a server's host key, as seen during the SSH handshake. */
class HostKeyInfo(
    val host: String,
    val port: Int,
    val keyType: String,
    val sha256Fingerprint: String,
    val keyBytes: ByteArray,
) {
    override fun toString(): String =
        "HostKeyInfo(host=$host, port=$port, keyType=$keyType, fp=$sha256Fingerprint)"
}

object HostKeys {
    /** OpenSSH-style SHA-256 fingerprint: "SHA256:<base64-no-padding>". */
    fun fingerprintSha256(keyBlob: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(keyBlob)
        val b64 = Base64.getEncoder().withoutPadding().encodeToString(digest)
        return "SHA256:$b64"
    }

    /** Parse the SSH wire-format key type name (first string in the key blob). */
    fun parseKeyType(keyBlob: ByteArray): String {
        if (keyBlob.size < 4) return "unknown"
        val len = ((keyBlob[0].toInt() and 0xFF) shl 24) or
            ((keyBlob[1].toInt() and 0xFF) shl 16) or
            ((keyBlob[2].toInt() and 0xFF) shl 8) or
            (keyBlob[3].toInt() and 0xFF)
        if (len <= 0 || 4 + len > keyBlob.size) return "unknown"
        return String(keyBlob, 4, len, Charsets.US_ASCII)
    }
}
