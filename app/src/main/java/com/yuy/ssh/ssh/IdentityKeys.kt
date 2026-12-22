package com.yuy.ssh.ssh

import java.util.Base64

/** Helpers for identity public keys (authorized_keys lines). */
object IdentityKeys {
    /**
     * Parse an authorized_keys line ("ssh-ed25519 AAAA... comment") into
     * (keyType, "SHA256:..." fingerprint). Returns null if it cannot be parsed.
     */
    fun parse(publicKeyAuthorized: String): Pair<String, String>? {
        val parts = publicKeyAuthorized.trim().split(Regex("\\s+"))
        if (parts.size < 2) return null
        val blob = runCatching { Base64.getDecoder().decode(parts[1]) }.getOrNull() ?: return null
        if (blob.isEmpty()) return null
        val keyType = HostKeys.parseKeyType(blob).takeIf { it != "unknown" } ?: parts[0]
        return keyType to HostKeys.fingerprintSha256(blob)
    }
}
