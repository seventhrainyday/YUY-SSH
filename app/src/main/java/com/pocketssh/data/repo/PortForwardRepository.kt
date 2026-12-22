package com.pocketssh.data.repo

import com.pocketssh.data.dao.PortForwardDao
import com.pocketssh.data.entity.PortForwardEntity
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
    suspend fun autoStartFor(connectionId: Long): List<PortForwardEntity> = dao.getAutoStart(connectionId)
    suspend fun getAll(): List<PortForwardEntity> = dao.getAll()
}
