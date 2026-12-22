package com.pocketssh.data.db

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.pocketssh.data.dao.ConnectionDao
import com.pocketssh.data.dao.TagDao
import com.pocketssh.data.entity.AuthType
import com.pocketssh.data.entity.ConnectionEntity
import com.pocketssh.data.entity.ConnectionJumpCrossRef
import com.pocketssh.data.entity.ConnectionTagCrossRef
import com.pocketssh.data.entity.TagEntity
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ConnectionDaoTest {

    private lateinit var db: AppDatabase
    private lateinit var connectionDao: ConnectionDao
    private lateinit var tagDao: TagDao

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            AppDatabase::class.java,
        ).allowMainThreadQueries().build()
        connectionDao = db.connectionDao()
        tagDao = db.tagDao()
    }

    @After
    fun tearDown() {
        db.close()
    }

    private fun newConnection(name: String, host: String = "10.0.0.1") = ConnectionEntity(
        name = name,
        host = host,
        port = 2222,
        username = "root",
        authType = AuthType.PASSWORD,
        createdAt = 1L,
        updatedAt = 1L,
    )

    @Test
    fun insert_then_read_back_with_defaults() = runTest {
        val id = connectionDao.insert(newConnection("vps-a"))
        val loaded = connectionDao.getById(id)
        assertEquals("vps-a", loaded?.connection?.name)
        assertEquals(2222, loaded?.connection?.port)
        assertEquals(AuthType.PASSWORD, loaded?.connection?.authType)
        assertTrue(loaded!!.tags.isEmpty())
    }

    @Test
    fun tags_are_resolved_through_junction() = runTest {
        val id = connectionDao.insert(newConnection("vps-b"))
        val tagId = tagDao.insert(TagEntity(name = "prod"))
        connectionDao.insertTagRefs(listOf(ConnectionTagCrossRef(id, tagId)))

        val loaded = connectionDao.getById(id)!!
        assertEquals(1, loaded.tags.size)
        assertEquals("prod", loaded.tags.first().name)
    }

    @Test
    fun favorite_and_last_used_update() = runTest {
        val id = connectionDao.insert(newConnection("vps-c"))
        connectionDao.setFavorite(id, true, now = 100L)
        connectionDao.touchLastUsed(id, now = 200L)

        val loaded = connectionDao.getById(id)!!.connection
        assertTrue(loaded.isFavorite)
        assertEquals(200L, loaded.lastUsedAt)

        val all = connectionDao.observeAll().first()
        assertEquals("vps-c", all.first().connection.name)
    }

    @Test
    fun jump_chain_order_is_preserved() = runTest {
        val target = connectionDao.insert(newConnection("target"))
        val jump1 = connectionDao.insert(newConnection("jump1"))
        val jump2 = connectionDao.insert(newConnection("jump2"))

        connectionDao.insertJumpRefs(
            listOf(
                ConnectionJumpCrossRef(target, jump2, sortOrder = 1),
                ConnectionJumpCrossRef(target, jump1, sortOrder = 0),
            )
        )
        assertEquals(listOf(jump1, jump2), connectionDao.getJumpIds(target))
    }

    @Test
    fun delete_connection_cascades_links() = runTest {
        val id = connectionDao.insert(newConnection("vps-d"))
        val tagId = tagDao.insert(TagEntity(name = "temp"))
        connectionDao.insertTagRefs(listOf(ConnectionTagCrossRef(id, tagId)))

        connectionDao.deleteById(id)

        assertNull(connectionDao.getById(id))
        assertTrue(connectionDao.getJumpIds(id).isEmpty())
    }
}
