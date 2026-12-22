package com.pocketssh.lock

import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64

/** Salted SHA-256 hashing for the app PIN. Pure JVM, unit-testable. */
object PinHasher {
    private val random = SecureRandom()

    fun newSalt(): ByteArray = ByteArray(16).also { random.nextBytes(it) }
    fun encode(bytes: ByteArray): String = Base64.getEncoder().encodeToString(bytes)
    fun decode(s: String): ByteArray = Base64.getDecoder().decode(s)

    fun hash(pin: String, salt: ByteArray): String {
        val md = MessageDigest.getInstance("SHA-256")
        md.update(salt)
        md.update(pin.toByteArray(Charsets.UTF_8))
        return encode(md.digest())
    }

    fun verify(pin: String, salt: ByteArray, expectedHash: String): Boolean =
        hash(pin, salt) == expectedHash
}
