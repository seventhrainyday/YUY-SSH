package com.yuy.ssh.backup

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.yuy.ssh.data.crypto.Cipher
import com.yuy.ssh.data.crypto.SecretEnvelope
import com.yuy.ssh.data.crypto.SecretsStore
import com.yuy.ssh.data.db.AppDatabase
import com.yuy.ssh.data.entity.AuthType
import com.yuy.ssh.data.repo.ConnectionInput
import com.yuy.ssh.data.repo.ConnectionRepository
import com.yuy.ssh.data.repo.PortForwardRepository
import com.yuy.ssh.data.repo.SnippetRepository
import com.yuy.ssh.data.settings.AppSettings
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Random

/** 6C: connections.agentForwarding survives backup export/import and sync snapshots. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AgentForwardingBackupTest {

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

    private class Env(val db: AppDatabase, val repo: ConnectionRepository, val bm: BackupManager)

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
        return Env(db, repo, bm)
    }

    @Test
    fun snapshot_and_backup_roundtrip_keep_agent_forwarding() = runBlocking {
        val src = newEnv()
        src.repo.saveConnection(
            ConnectionInput(
                name = "fwd", host = "10.0.0.1", port = 22, username = "root",
                authType = AuthType.PASSWORD, secret = "pw", agentForwarding = true,
            )
        )
        src.repo.saveConnection(
            ConnectionInput(name = "plain", host = "10.0.0.2", port = 22, username = "root", authType = AuthType.PASSWORD)
        )
        val snap = src.bm.snapshotData()
        assertEquals(true, snap.connections.first { it.name == "fwd" }.agentForwarding)
        assertEquals(false, snap.connections.first { it.name == "plain" }.agentForwarding)

        // 克隆连接也带上开关
        val fwdId = src.repo.observeConnections().first().first { it.connection.name == "fwd" }.connection.id
        val cloneId = src.repo.cloneConnection(fwdId)!!
        assertTrue(src.repo.getConnection(cloneId)!!.connection.agentForwarding)

        // 加密备份 → 新库导入 → DB 里的值与备份里一致
        val payload = src.bm.exportEncrypted("pw-1")
        val dst = newEnv()
        dst.bm.importEncrypted("pw-1", payload)
        val fwd = dst.repo.observeConnections().first().first { it.connection.name == "fwd" }.connection
        assertEquals(true, fwd.agentForwarding)
        val plain = dst.repo.observeConnections().first().first { it.connection.name == "plain" }.connection
        assertEquals(false, plain.agentForwarding)
    }
}
