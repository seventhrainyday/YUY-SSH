package com.yuy.ssh.backup

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.yuy.ssh.data.crypto.Cipher
import com.yuy.ssh.data.crypto.SecretEnvelope
import com.yuy.ssh.data.crypto.SecretsStore
import com.yuy.ssh.data.db.AppDatabase
import com.yuy.ssh.data.entity.AuthType
import com.yuy.ssh.data.entity.IdentityEntity
import com.yuy.ssh.data.repo.ConnectionInput
import com.yuy.ssh.data.repo.ConnectionRepository
import com.yuy.ssh.data.repo.PortForwardRepository
import com.yuy.ssh.data.repo.SnippetRepository
import com.yuy.ssh.data.settings.AppSettings
import com.yuy.ssh.ssh.ConnectionConfigFactory
import com.yuy.ssh.ssh.SshAuth
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Random

/** Phase 4A: backup v3 (incl. identities) roundtrip, v1 compat, conflicts, atomicity. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class BackupV2IdentitiesTest {

    private class SimpleCipher : Cipher {
        override fun encrypt(plaintext: ByteArray): SecretEnvelope {
            val iv = ByteArray(12).also { Random().nextBytes(it) }
            val out = ByteArray(plaintext.size) { i -> (plaintext[i].toInt() xor iv[i % iv.size].toInt()).toByte() }
            return SecretEnvelope(out, iv, 1)
        }
        override fun decrypt(envelope: SecretEnvelope): ByteArray =
            ByteArray(envelope.ciphertext.size) { i ->
                (envelope.ciphertext[i].toInt() xor envelope.iv[i % envelope.iv.size].toInt()).toByte()
            }
    }

    private class Env(val db: AppDatabase, val secrets: SecretsStore, val repo: ConnectionRepository, val bm: BackupManager)

    private fun newEnv(): Env {
        val db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), AppDatabase::class.java)
            .allowMainThreadQueries().build()
        val secrets = SecretsStore(db.secretDao(), SimpleCipher())
        val repo = ConnectionRepository(db.connectionDao(), db.groupDao(), db.tagDao(), db.proxyDao(), secrets)
        val bm = BackupManager(
            connectionRepo = repo,
            snippetRepo = SnippetRepository(db.snippetDao()),
            portForwardRepository = PortForwardRepository(db.portForwardDao()),
            knownHostDao = db.knownHostDao(),
            identityDao = db.identityDao(),
            authDao = db.authDao(),
            db = db,
            secretsStore = secrets,
            appSettings = AppSettings(ApplicationProvider.getApplicationContext()),
        )
        return Env(db, secrets, repo, bm)
    }

    private val PEM = "-----BEGIN OPENSSH PRIVATE KEY-----\nAAAA\n-----END OPENSSH PRIVATE KEY-----\n"

    private suspend fun seedIdentityWithBoundHost(env: Env): Long {
        val alias = env.secrets.newAlias().also { env.secrets.put(it, PEM) }
        val passAlias = env.secrets.newAlias().also { env.secrets.put(it, "kpass") }
        val id = env.db.identityDao().insert(
            IdentityEntity(
                name = "ops-key", keyType = "ssh-ed25519", publicKey = "ssh-ed25519 AAAA",
                fingerprint = "SHA256:aaa", secretAlias = alias, passphraseAlias = passAlias,
                comment = "", createdAt = 1, updatedAt = 1,
            )
        )
        val cid = env.repo.saveConnection(
            ConnectionInput(
                name = "web1", host = "10.0.0.1", port = 22, username = "root",
                authType = AuthType.PRIVATE_KEY, secret = "",
            )
        )
        env.repo.setConnectionIdentity(cid, id)
        return cid
    }

    @Test
    fun v3_roundtrip_rebinds_identity_and_host_can_authenticate() = runBlocking {
        val src = newEnv()
        seedIdentityWithBoundHost(src)
        val payload = src.bm.exportEncrypted("pass-1")

        val dst = newEnv()
        val summary = dst.bm.importEncrypted("pass-1", payload)

        assert(summary.identities == 1) { "identities=${summary.identities}" }
        assert(summary.connections == 1) { "connections=${summary.connections}" }
        assert(summary.warnings.isEmpty()) { "warnings=${summary.warnings}" }

        val cw = dst.repo.observeConnections().first().first { it.connection.name == "web1" }
        val identityId = cw.connection.identityId
        assert(identityId != null) { "identity not rebound" }
        val identity = dst.db.identityDao().getById(identityId!!)!!
        assert(identity.name == "ops-key")

        // the identity's private key (and passphrase) survived the roundtrip
        assert(dst.secrets.get(identity.secretAlias!!) == PEM)

        // and the host can authenticate with it
        val cfg = ConnectionConfigFactory(dst.repo, dst.secrets, dst.db.identityDao(), dst.db.authDao()).build(cw.connection)
        val auth = cfg.auth
        assert(auth is SshAuth.PrivateKey) { "auth=$auth" }
        assert((auth as SshAuth.PrivateKey).pem == PEM)
        assert(auth.passphrase == "kpass")
    }

    @Test
    fun legacy_v1_backup_without_identities_imports() = runBlocking {
        val v1 = BackupData(
            version = 1,
            connections = listOf(
                BackupConnection(
                    name = "old-host", host = "1.2.3.4", port = 22, username = "root",
                    authType = "PASSWORD", secret = "pw", postLoginCommand = "", vendor = "",
                    region = "", expireAt = -1L, notes = "", group = "", tags = emptyList(),
                    isFavorite = false, jumps = emptyList(), proxyName = "",
                )
            ),
            snippets = listOf(BackupSnippet("", "df", "df -h")),
        )
        val payload = PassphraseCrypto.encrypt("oldpw", BackupCodec.encode(v1).toByteArray(Charsets.UTF_8))

        val dst = newEnv()
        val s = dst.bm.importEncrypted("oldpw", payload)
        assert(s.connections == 1 && s.snippets == 1 && s.identities == 0) { "$s" }
        assert(s.warnings.isEmpty()) { "warnings=${s.warnings}" }
        val c = dst.repo.observeConnections().first().first().connection
        assert(c.name == "old-host")
    }

    @Test
    fun v1_private_key_connection_without_secret_warns() = runBlocking {
        val v1 = BackupData(
            version = 1,
            connections = listOf(
                BackupConnection(
                    name = "key-host", host = "1.2.3.4", port = 22, username = "root",
                    authType = "PRIVATE_KEY", secret = "", postLoginCommand = "", vendor = "",
                    region = "", expireAt = -1L, notes = "", group = "", tags = emptyList(),
                    isFavorite = false, jumps = emptyList(), proxyName = "",
                )
            ),
        )
        val payload = PassphraseCrypto.encrypt("p", BackupCodec.encode(v1).toByteArray(Charsets.UTF_8))
        val dst = newEnv()
        val s = dst.bm.importEncrypted("p", payload)
        assert(s.warnings.any { it.contains("key-host") && it.contains("私钥") }) { "warnings=${s.warnings}" }
    }

    private suspend fun exportWithIdentityNamed(env: Env, name: String, secret: String): String {
        val alias = env.secrets.newAlias().also { env.secrets.put(it, secret) }
        env.db.identityDao().insert(
            IdentityEntity(
                name = name, keyType = "ssh-ed25519", publicKey = "ssh-ed25519 AAAA",
                fingerprint = "SHA256:x", secretAlias = alias, passphraseAlias = null,
                comment = "", createdAt = 1, updatedAt = 1,
            )
        )
        return env.bm.exportEncrypted("pw")
    }

    @Test
    fun same_name_conflict_skip_rename_overwrite() = runBlocking {
        // source backup has identity "k1" with secret "new"
        val src = newEnv()
        val payload = exportWithIdentityNamed(src, "k1", "new")

        for (mode in IdentityConflict.entries) {
            val dst = newEnv()
            val existingAlias = dst.secrets.newAlias().also { dst.secrets.put(it, "old") }
            dst.db.identityDao().insert(
                IdentityEntity(
                    name = "k1", keyType = "ssh-ed25519", publicKey = "ssh-ed25519 OLD",
                    fingerprint = "SHA256:old", secretAlias = existingAlias, passphraseAlias = null,
                    comment = "", createdAt = 1, updatedAt = 1,
                )
            )
            val s = dst.bm.importEncrypted("pw", payload, mode)
            val all = dst.db.identityDao().getAll()
            when (mode) {
                IdentityConflict.SKIP -> {
                    assert(all.size == 1) { "SKIP -> $all" }
                    assert(dst.secrets.get(all[0].secretAlias!!) == "old")
                    assert(s.warnings.any { it.contains("跳过") }) { "${s.warnings}" }
                }
                IdentityConflict.RENAME -> {
                    assert(all.size == 2) { "RENAME -> $all" }
                    assert(all.any { it.name.contains("导入") }) { "$all" }
                }
                IdentityConflict.OVERWRITE -> {
                    assert(all.size == 1) { "OVERWRITE -> $all" }
                    assert(dst.secrets.get(all[0].secretAlias!!) == "new")
                }
            }
        }
    }

    @Test
    fun wrong_passphrase_leaves_database_untouched() = runBlocking {
        val src = newEnv()
        seedIdentityWithBoundHost(src)
        val payload = src.bm.exportEncrypted("right")

        val dst = newEnv()
        var threw = false
        try {
            dst.bm.importEncrypted("wrong", payload)
        } catch (e: Throwable) {
            threw = true
        }
        assert(threw) { "expected passphrase failure" }
        assert(dst.repo.observeConnections().first().isEmpty()) { "partial import happened" }
        assert(dst.db.identityDao().getAll().isEmpty())
    }
}
