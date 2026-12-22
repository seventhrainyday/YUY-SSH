package com.pocketssh.data.db

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.pocketssh.data.dao.ConnectionDao
import com.pocketssh.data.dao.PortForwardDao
import com.pocketssh.data.entity.ConnectionEntity
import com.pocketssh.data.entity.ForwardType
import com.pocketssh.data.entity.PortForwardEntity
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PortForwardDaoTest {

    private lateinit var db: AppDatabase
    private lateinit var dao: PortForwardDao
    private lateinit var connectionDao: ConnectionDao

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            AppDatabase::class.java,
        ).allowMainThreadQueries().build()
        dao = db.portForwardDao()
        connectionDao = db.connectionDao()
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun observe_by_connection_and_auto_start_filter() = runTest {
        val c1 = connectionDao.insert(ConnectionEntity(name = "c1", host = "h", createdAt = 0, updatedAt = 0))
        val c2 = connectionDao.insert(ConnectionEntity(name = "c2", host = "h", createdAt = 0, updatedAt = 0))
        dao.insert(PortForwardEntity(connectionId = c1, type = ForwardType.LOCAL, bindPort = 8080, destHost = "h", destPort = 80, autoStart = true))
        dao.insert(PortForwardEntity(connectionId = c1, type = ForwardType.DYNAMIC, bindPort = 1080, autoStart = false))
        dao.insert(PortForwardEntity(connectionId = c2, type = ForwardType.REMOTE, bindPort = 9000, destHost = "h", destPort = 90, autoStart = true))

        assertEquals(2, dao.observeByConnection(c1).first().size)
        val auto = dao.getAutoStart(c1)
        assertEquals(1, auto.size)
        assertTrue(auto.first().autoStart)
        assertEquals(ForwardType.LOCAL, auto.first().type)
    }

    @Test
    fun update_and_delete() = runTest {
        val c1 = connectionDao.insert(ConnectionEntity(name = "c1", host = "h", createdAt = 0, updatedAt = 0))
        val f = PortForwardEntity(connectionId = c1, type = ForwardType.LOCAL, bindPort = 8080)
        val id = dao.insert(f)
        val loaded = dao.observeByConnection(c1).first().first()
        dao.update(loaded.copy(bindPort = 9090))
        assertEquals(9090, dao.observeByConnection(c1).first().first().bindPort)

        dao.delete(dao.observeByConnection(c1).first().first())
        assertTrue(dao.observeByConnection(c1).first().isEmpty())
        assertEquals(id, loaded.id)
    }
}
