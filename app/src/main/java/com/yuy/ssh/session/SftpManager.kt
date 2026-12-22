package com.yuy.ssh.session

import com.yuy.ssh.data.dao.KnownHostDao
import com.yuy.ssh.data.entity.KnownHostEntity
import com.yuy.ssh.data.repo.ConnectionRepository
import com.yuy.ssh.ssh.ConnectionConfigFactory
import com.yuy.ssh.ssh.HostKeyVerifier
import com.yuy.ssh.ssh.JschEngine
import com.yuy.ssh.ssh.SftpErrorKind
import com.yuy.ssh.ssh.SftpException
import com.yuy.ssh.ssh.SftpSession
import com.yuy.ssh.ui.terminal.HostKeyPrompt
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Owns dedicated SFTP sessions (one independent SSH connection per connection id,
 * reference-counted so the transfer queue can keep it alive after the screen closes).
 */
@Singleton
class SftpManager @Inject constructor(
    private val repo: ConnectionRepository,
    private val configFactory: ConnectionConfigFactory,
    private val knownHostDao: KnownHostDao,
) {
    private val engine = JschEngine()

    private class Entry(val session: SftpSession) {
        var refs: Int = 0
    }

    private val lock = Any()
    private val sessions = HashMap<Long, Entry>()

    private val _hostKeyPrompt = MutableStateFlow<HostKeyPrompt?>(null)
    val hostKeyPrompt: StateFlow<HostKeyPrompt?> = _hostKeyPrompt.asStateFlow()
    @Volatile private var pendingDecision: CompletableDeferred<Boolean>? = null

    fun answerHostKey(accept: Boolean) {
        pendingDecision?.complete(accept)
    }

    private val verifier = HostKeyVerifier { info ->
        val existing = runBlocking { knownHostDao.find(info.host, info.port, info.keyType) }
        if (existing != null && existing.sha256Fingerprint == info.sha256Fingerprint) {
            true
        } else {
            val deferred = CompletableDeferred<Boolean>()
            pendingDecision = deferred
            _hostKeyPrompt.value = HostKeyPrompt(info, existing)
            val accepted = runBlocking { deferred.await() }
            _hostKeyPrompt.value = null
            pendingDecision = null
            if (accepted) {
                runBlocking {
                    knownHostDao.upsert(
                        KnownHostEntity(
                            host = info.host,
                            port = info.port,
                            keyType = info.keyType,
                            sha256Fingerprint = info.sha256Fingerprint,
                            addedAt = System.currentTimeMillis(),
                        )
                    )
                }
                true
            } else {
                false
            }
        }
    }

    /** Acquire (and lazily open) a dedicated SFTP session for [connectionId]. */
    suspend fun acquire(connectionId: Long): SftpSession {
        synchronized(lock) {
            sessions[connectionId]?.let { it.refs++; return it.session }
        }
        val connection = repo.getConnection(connectionId)?.connection
            ?: throw SftpException(SftpErrorKind.NOT_FOUND, "连接不存在")
        val config = configFactory.build(connection)
        val opened = withContext(Dispatchers.IO) { engine.openSftp(config, verifier) }
        synchronized(lock) {
            val existing = sessions[connectionId]
            if (existing != null) {
                existing.refs++
                runCatching { opened.close() }
                return existing.session
            }
            sessions[connectionId] = Entry(opened).also { it.refs = 1 }
            return opened
        }
    }

    fun release(connectionId: Long) {
        synchronized(lock) {
            val e = sessions[connectionId] ?: return
            e.refs -= 1
            if (e.refs <= 0) {
                sessions.remove(connectionId)
                runCatching { e.session.close() }
            }
        }
    }

    fun closeAll() {
        synchronized(lock) {
            sessions.values.forEach { runCatching { it.session.close() } }
            sessions.clear()
        }
    }
}
