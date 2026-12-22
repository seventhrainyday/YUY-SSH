package com.pocketssh.ssh

import com.jcraft.jsch.JSch
import com.jcraft.jsch.KeyPair
import java.io.ByteArrayOutputStream

/** Key pair generation (Ed25519 / RSA / ECDSA) using JSch, with optional passphrase. */
object KeyGen {

    enum class KeyType(val jschType: Int, val bits: Int) {
        ED25519(KeyPair.ED25519, 256),
        RSA(KeyPair.RSA, 3072),
        ECDSA(KeyPair.ECDSA, 256),
    }

    data class Generated(val privateKeyPem: String, val publicKeyAuthorized: String)

    fun generate(
        type: KeyType,
        passphrase: String? = null,
        comment: String = "pocketssh",
    ): Generated {
        SshCrypto.ensureProvider()
        val jsch = JSch()
        val kp = KeyPair.genKeyPair(jsch, type.jschType, type.bits)
        val passBytes = passphrase?.takeIf { it.isNotEmpty() }?.toByteArray()

        val privOut = ByteArrayOutputStream()
        // OpenSSH v1 private key format (uniform across key types, supports passphrase).
        kp.writeOpenSSHv1PrivateKey(privOut, passBytes)

        val pubOut = ByteArrayOutputStream()
        kp.writePublicKey(pubOut, comment)

        return Generated(
            privateKeyPem = privOut.toString("UTF-8"),
            publicKeyAuthorized = pubOut.toString("UTF-8").trim(),
        )
    }
}
