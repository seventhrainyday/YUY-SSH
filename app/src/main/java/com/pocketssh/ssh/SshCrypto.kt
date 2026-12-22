package com.pocketssh.ssh

import com.jcraft.jsch.JSch
import org.bouncycastle.jce.provider.BouncyCastleProvider
import java.security.Security

/**
 * On Android (and any JVM with Conscrypt installed) the platform EdDSA provider
 * returns keys that don't implement `EdECPublicKey`, which makes JSch's default
 * JCE Ed25519 implementation throw ClassCastException. Register BouncyCastle and
 * point JSch's EdDSA implementation at its bundled BC classes instead.
 */
object SshCrypto {
    @Volatile
    private var initialized = false

    fun ensureProvider() {
        if (initialized) return
        synchronized(this) {
            if (initialized) return
            if (Security.getProvider(BouncyCastleProvider.PROVIDER_NAME) == null) {
                Security.addProvider(BouncyCastleProvider())
            }
            JSch.setConfig("keypairgen.eddsa", "com.jcraft.jsch.bc.KeyPairGenEdDSA")
            JSch.setConfig("keypairgen_fromprivate.eddsa", "com.jcraft.jsch.bc.KeyPairGenEdDSA")
            JSch.setConfig("ssh-ed25519", "com.jcraft.jsch.bc.SignatureEd25519")
            initialized = true
        }
    }
}
