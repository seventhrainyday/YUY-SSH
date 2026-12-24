package com.yuy.ssh.data.db

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.yuy.ssh.data.entity.SnippetEntity
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/** Migration 5 -> 6: adds snippets.autoRun and connections.autoRunSnippets (both default 0). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class Migration5To6Test {

    @Test
    fun migrate_5_to_6_adds_columns_and_keeps_data() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbName = "migration-5-6-test.db"
        val dbFile = context.getDatabasePath(dbName)
        dbFile.parentFile?.mkdirs()
        if (dbFile.exists()) dbFile.delete()

        val schemaFile = File("schemas/com.yuy.ssh.data.db.AppDatabase/5.json")
        assertTrue("missing 5.json", schemaFile.exists())
        val database = JSONObject(schemaFile.readText()).getJSONObject("database")

        val sqlite = SQLiteDatabase.openOrCreateDatabase(dbFile, null)
        val entities = database.getJSONArray("entities")
        for (i in 0 until entities.length()) {
            val e = entities.getJSONObject(i)
            val table = e.getString("tableName")
            sqlite.execSQL(e.getString("createSql").replace("\${TABLE_NAME}", table))
            val indices = e.optJSONArray("indices")
            if (indices != null) for (k in 0 until indices.length()) {
                sqlite.execSQL(indices.getJSONObject(k).getString("createSql").replace("\${TABLE_NAME}", table))
            }
        }
        val setup = database.getJSONArray("setupQueries")
        for (i in 0 until setup.length()) sqlite.execSQL(setup.getString(i))
        sqlite.version = 5
        sqlite.execSQL("INSERT INTO snippets (id, category, title, command, sortOrder) VALUES (1,'','df','df -h',0)")
        sqlite.execSQL(
            "INSERT INTO connections (id,name,host,port,username,authType,postLoginCommand,vendor,region,isFavorite,notes,createdAt,updatedAt) " +
                "VALUES (1,'legacy','10.0.0.1',22,'root','PASSWORD','','','',0,'',1,1)"
        )
        sqlite.close()

        val room = Room.databaseBuilder(context, AppDatabase::class.java, dbName)
            .addMigrations(MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7, MIGRATION_7_8, MIGRATION_8_9)
            .allowMainThreadQueries()
            .build()
        try {
            val snippets = runBlocking { room.snippetDao().observeAll().first() }
            assertEquals(1, snippets.size)
            assertEquals(false, snippets[0].autoRun)
            val c = runBlocking { room.connectionDao().getById(1) }
            assertEquals("legacy", c?.connection?.name)
            assertEquals(false, c?.connection?.autoRunSnippets)
            // new column is writable
            runBlocking { room.snippetDao().update(snippets[0].copy(autoRun = true)) }
            assertEquals(true, runBlocking { room.snippetDao().observeAll().first() }[0].autoRun)
        } finally {
            room.close()
        }
    }
}
