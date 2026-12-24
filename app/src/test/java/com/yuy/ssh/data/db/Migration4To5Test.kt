package com.yuy.ssh.data.db

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.yuy.ssh.data.entity.IdentityEntity
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/**
 * Migration 4 -> 5: builds a real v4 database from the exported Room schema
 * (`schemas/.../4.json`), then opens it with Room + MIGRATION_4_5 and verifies that
 * legacy connections survive and the new `identities` table / identityId column work.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class Migration4To5Test {

    @Test
    fun migrate_4_to_5_preserves_connections_and_creates_identities() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbName = "migration-4-5-test.db"
        val dbFile = context.getDatabasePath(dbName)
        dbFile.parentFile?.mkdirs()
        if (dbFile.exists()) dbFile.delete()

        // ---- build a v4 database from the exported schema ----
        val schemaFile = File("schemas/com.yuy.ssh.data.db.AppDatabase/4.json")
        assertTrue("missing exported v4 schema: ${schemaFile.absolutePath}", schemaFile.exists())
        val database = JSONObject(schemaFile.readText()).getJSONObject("database")

        val sqlite = SQLiteDatabase.openOrCreateDatabase(dbFile, null)
        val entities = database.getJSONArray("entities")
        for (i in 0 until entities.length()) {
            val e = entities.getJSONObject(i)
            val table = e.getString("tableName")
            sqlite.execSQL(e.getString("createSql").replace("\${TABLE_NAME}", table))
            val indices = e.optJSONArray("indices")
            if (indices != null) {
                for (k in 0 until indices.length()) {
                    val idx = indices.getJSONObject(k)
                    sqlite.execSQL(idx.getString("createSql").replace("\${TABLE_NAME}", table))
                }
            }
        }
        val setup = database.getJSONArray("setupQueries")
        for (i in 0 until setup.length()) sqlite.execSQL(setup.getString(i))
        sqlite.version = 4
        sqlite.execSQL(
            "INSERT INTO connections (id,name,host,port,username,authType,postLoginCommand,vendor,region,isFavorite,notes,createdAt,updatedAt) " +
                "VALUES (1,'legacy','10.0.0.1',22,'root','PASSWORD','','','',0,'',1,1)"
        )
        sqlite.close()

        // ---- open with Room (v5 + migration) ----
        val room = Room.databaseBuilder(context, AppDatabase::class.java, dbName)
            .addMigrations(MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7, MIGRATION_7_8, MIGRATION_8_9)
            .allowMainThreadQueries()
            .build()
        try {
            val conn = runBlocking { room.connectionDao().getById(1) }
            assertNotNull("legacy connection must survive migration", conn)
            assertEquals("legacy", conn!!.connection.name)
            assertEquals("10.0.0.1", conn.connection.host)
            assertEquals(22, conn.connection.port)
            assertNull(conn.connection.identityId)

            val id = runBlocking {
                room.identityDao().insert(
                    IdentityEntity(
                        name = "k1",
                        keyType = "ssh-ed25519",
                        publicKey = "ssh-ed25519 AAAA",
                        fingerprint = "SHA256:x",
                        createdAt = 1,
                        updatedAt = 1,
                    )
                )
            }
            assertEquals("k1", runBlocking { room.identityDao().getById(id) }?.name)

            runBlocking { room.connectionDao().setIdentity(1, id, 2) }
            assertEquals(id, runBlocking { room.connectionDao().getById(1) }?.connection?.identityId)
        } finally {
            room.close()
        }
    }
}
