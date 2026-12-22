package com.yuy.ssh.data.db

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * v4 -> v5: adds the `identities` table (reusable SSH keys) and a nullable
 * `connections.identityId` column. Existing connections/credentials are preserved.
 */
val MIGRATION_4_5 = object : Migration(4, 5) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `identities` (" +
                "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`name` TEXT NOT NULL, " +
                "`keyType` TEXT NOT NULL, " +
                "`publicKey` TEXT NOT NULL, " +
                "`fingerprint` TEXT NOT NULL, " +
                "`secretAlias` TEXT, " +
                "`passphraseAlias` TEXT, " +
                "`comment` TEXT NOT NULL, " +
                "`createdAt` INTEGER NOT NULL, " +
                "`updatedAt` INTEGER NOT NULL)"
        )
        db.execSQL("ALTER TABLE `connections` ADD COLUMN `identityId` INTEGER")
    }
}
