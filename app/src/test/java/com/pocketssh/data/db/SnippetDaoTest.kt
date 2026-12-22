package com.pocketssh.data.db

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.pocketssh.data.dao.SnippetDao
import com.pocketssh.data.entity.SnippetEntity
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
class SnippetDaoTest {

    private lateinit var db: AppDatabase
    private lateinit var dao: SnippetDao

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            AppDatabase::class.java,
        ).allowMainThreadQueries().build()
        dao = db.snippetDao()
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun insert_observe_ordered_by_category() = runTest {
        dao.insert(SnippetEntity(category = "log", title = "df", command = "df -h"))
        dao.insert(SnippetEntity(category = "", title = "uptime", command = "uptime"))

        val all = dao.observeAll().first()
        assertEquals(2, all.size)
        // category "" sorts before "log"
        assertEquals("uptime", all.first().title)
    }

    @Test
    fun update_then_delete() = runTest {
        val id = dao.insert(SnippetEntity(category = "x", title = "t", command = "c"))
        val loaded = dao.observeAll().first().first()
        dao.update(loaded.copy(title = "t2", command = "c2"))
        assertEquals("t2", dao.observeAll().first().first().title)

        dao.delete(dao.observeAll().first().first())
        assertTrue(dao.observeAll().first().isEmpty())
        assertEquals(id, loaded.id)
    }
}
