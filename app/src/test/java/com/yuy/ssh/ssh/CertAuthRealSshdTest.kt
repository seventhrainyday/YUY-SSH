package com.yuy.ssh.ssh

import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * 证书认证实测：JSch（mwiede 2.28.9 的 OpenSshCertificateAwareIdentityFile）把 OpenSSH 证书
 * 上送真实 OpenSSH 服务器（AuthorizedKeysFile none + TrustedUserCAKeys，只认 CA 签发的证书）。
 * 夹具不存在时跳过（夹具搭建步骤见 docs/DEVICE-ACCEPTANCE.md §18）。
 */
class CertAuthRealSshdTest {

    private fun fixture(): File {
        val dir = File("/tmp/yuy-ca-test")
        org.junit.Assume.assumeTrue("需要 /tmp/yuy-ca-test 夹具（真实 sshd 22024）", File(dir, "id_user-cert.pub").exists())
        return dir
    }

    @Test
    fun cert_auth_against_real_openssh() {
        val dir = fixture()
        val pem = File(dir, "id_user").readText()
        val cert = File(dir, "id_user-cert.pub").readText()
        val engine = JschEngine()
        val out = StringBuilder()
        val latch = CountDownLatch(1)
        val handle = engine.open(
            config = SshConnectConfig(
                host = "127.0.0.1", port = 22024, username = "hermes",
                auth = SshAuth.PrivateKey(pem, null, cert),
                connectTimeoutMs = 10_000,
            ),
            verifier = { true },
            onOutput = { bytes ->
                out.append(String(bytes, Charsets.UTF_8))
                if (out.contains("CERT_JSH_OK") && out.contains("hermes")) latch.countDown()
            },
            onDisconnected = {},
        )
        try {
            assertTrue("connected", handle.connected)
            handle.write("echo CERT_JSH_OK; whoami\n".toByteArray())
            val ok = latch.await(10, TimeUnit.SECONDS)
            println("OUT=[" + out + "]")
            assertTrue("output should contain marker: $out", ok)
            assertTrue("whoami output: $out", out.contains("hermes"))
        } finally {
            handle.close()
        }
    }

    @Test
    fun bare_private_key_is_rejected_by_ca_only_server() {
        val dir = fixture()
        val pem = File(dir, "id_user").readText()
        val engine = JschEngine()
        var thrown: Throwable? = null
        try {
            engine.open(
                config = SshConnectConfig(
                    host = "127.0.0.1", port = 22024, username = "hermes",
                    auth = SshAuth.PrivateKey(pem, null, null),
                    connectTimeoutMs = 10_000,
                ),
                verifier = { true }, onOutput = {}, onDisconnected = {},
            ).close()
        } catch (t: Throwable) {
            thrown = t
        }
        assertNotNull("expected auth failure without cert", thrown)
    }
}
