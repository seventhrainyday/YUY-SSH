package com.yuy.ssh.ssh

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import com.yuy.ssh.ui.auth.certStatus
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.util.Base64

class SshCertTest {

    private fun sshString(b: ByteArray): ByteArray {
        val out = ByteArrayOutputStream()
        out.write((b.size ushr 24) and 0xff); out.write((b.size ushr 16) and 0xff)
        out.write((b.size ushr 8) and 0xff); out.write(b.size and 0xff)
        out.write(b)
        return out.toByteArray()
    }
    private fun sshString(s: String) = sshString(s.toByteArray(Charsets.UTF_8))
    private fun u64(v: Long): ByteArray = byteArrayOf(
        (v ushr 56).toByte(), (v ushr 48).toByte(), (v ushr 40).toByte(), (v ushr 32).toByte(),
        (v ushr 24).toByte(), (v ushr 16).toByte(), (v ushr 8).toByte(), v.toByte())

    private fun buildEd25519Cert(keyId: String, principals: List<String>, after: Long, before: Long): String {
        val out = ByteArrayOutputStream()
        out.write(sshString("ssh-ed25519-cert-v01@openssh.com"))
        out.write(sshString(ByteArray(32) { 7 }))          // nonce
        out.write(sshString(ByteArray(32) { 3 }))          // pk
        out.write(u64(42))                                  // serial
        out.write(byteArrayOf(0, 0, 0, 1))                 // type = user
        out.write(sshString(keyId))
        val pl = ByteArrayOutputStream(); principals.forEach { pl.write(sshString(it)) }
        out.write(sshString(pl.toByteArray()))
        out.write(u64(after))
        out.write(u64(before))
        out.write(sshString(ByteArray(0)))                 // critical options
        out.write(sshString(ByteArray(0)))                 // extensions
        out.write(sshString(ByteArray(0)))                 // signature key
        out.write(sshString(ByteArray(0)))                 // signature
        val b64 = Base64.getEncoder().encodeToString(out.toByteArray())
        return "ssh-ed25519-cert-v01@openssh.com $b64 user@host"
    }

    @Test fun parses_ed25519_cert_common_fields() {
        val line = buildEd25519Cert("alice@example", listOf("alice", "root"), 1700000000L, 1700086400L)
        val info = SshCert.parse(line)
        assertNotNull(info)
        info!!
        assertEquals("ssh-ed25519", info.keyType)
        assertEquals("alice@example", info.keyId)
        assertEquals(listOf("alice", "root"), info.principals)
        assertEquals(1700000000L, info.validAfter)
        assertEquals(1700086400L, info.validBefore)
        assertTrue(info.fingerprint.startsWith("SHA256:"))
    }

    @Test fun rejects_plain_public_key_and_garbage() {
        assertNull(SshCert.parse("ssh-ed25519 AAAAC3NzaC1lZDI1NTE5AAAAIAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA me"))
        assertNull(SshCert.parse(""))
        assertNull(SshCert.parse("ssh-ed25519-cert-v01@openssh.com !!!notbase64"))
    }

    @Test fun certStatus_buckets() {
        val now = 1_700_000_000L
        assertEquals("已过期", certStatus(now - 10, now))
        assertEquals("即将到期", certStatus(now + 3 * 86400, now))
        assertEquals("有效", certStatus(now + 30 * 86400, now))
        assertEquals("长期", certStatus(0, now))
    }
}
