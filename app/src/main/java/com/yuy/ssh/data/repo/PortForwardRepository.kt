package com.yuy.ssh.data.repo

import com.yuy.ssh.data.dao.PortForwardDao
import com.yuy.ssh.data.entity.PortForwardEntity
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class PortForwardRepository @Inject constructor(
    private val dao: PortForwardDao,
) {
    fun observeByConnection(connectionId: Long): Flow<List<PortForwardEntity>> =
        dao.observeByConnection(connectionId)

    suspend fun save(forward: PortForwardEntity): Long =
        if (forward.id == 0L) dao.insert(forward) else {
            dao.update(forward)
            forward.id
        }

    suspend fun delete(forward: PortForwardEntity) = dao.delete(forward)

    /** 6B 同步：清空（配合全量替换导入）。 */
    suspend fun clearAll() = dao.clearAll()
    suspend fun autoStartFor(connectionId: Long): List<PortForwardEntity> = dao.getAutoStart(connectionId)
    suspend fun getAll(): List<PortForwardEntity> = dao.getAll()
    fun observeAll(): Flow<List<PortForwardEntity>> = dao.observeAll()
}
