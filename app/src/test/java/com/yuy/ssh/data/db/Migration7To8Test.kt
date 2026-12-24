package com.yuy.ssh.data.db

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/** 6C Migration 7 -> 8: adds connections.agentForwarding (default 0), keeps existing rows. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class Migration7To8Test {

    @Test
    fun migrate_7_to_8_adds_agent_forwarding_default_false_and_keeps_data() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbName = "migration-7-8-test.db"
        val dbFile = context.getDatabasePath(dbName)
        dbFile.parentFile?.mkdirs()
        if (dbFile.exists()) dbFile.delete()

        val schemaFile = File("schemas/com.yuy.ssh.data.db.AppDatabase/7.json")
        assertTrue("missing 7.json", schemaFile.exists())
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
        sqlite.version = 7
        sqlite.execSQL(
            "INSERT INTO connections (id,name,host,port,username,authType,postLoginCommand,vendor,region,isFavorite,autoRunSnippets,notes,createdAt,updatedAt) " +
                "VALUES (1,'legacy','10.0.0.1',22,'root','PASSWORD','','','',0,0,'',1,1)"
        )
        sqlite.close()

        val room = Room.databaseBuilder(context, AppDatabase::class.java, dbName)
            .addMigrations(MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7, MIGRATION_7_8, MIGRATION_8_9)
            .allowMainThreadQueries()
            .build()
        try {
            val c = runBlocking { room.connectionDao().getById(1) }
            assertEquals("legacy", c?.connection?.name)
            assertFalse(c?.connection?.agentForwarding ?: true)
            // writable
            runBlocking { room.connectionDao().update(c!!.connection.copy(agentForwarding = true)) }
            assertTrue(runBlocking { room.connectionDao().getById(1) }!!.connection.agentForwarding)
        } finally {
            room.close()
        }
    }
}
