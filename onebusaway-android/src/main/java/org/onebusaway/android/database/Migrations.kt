package org.onebusaway.android.database

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("CREATE TABLE IF NOT EXISTS `alerts` (`id` TEXT NOT NULL, PRIMARY KEY(`id`))")
    }
}

/**
 * Adds the columns that back the region-wide alerts inbox to the existing `alerts` table.
 * Additive only: existing id-only rows are preserved (the new columns default to NULL,
 * or 0 for `isRead`).
 */
val MIGRATION_2_3 = object : Migration(2, 3) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE `alerts` ADD COLUMN `title` TEXT")
        db.execSQL("ALTER TABLE `alerts` ADD COLUMN `description` TEXT")
        db.execSQL("ALTER TABLE `alerts` ADD COLUMN `url` TEXT")
        db.execSQL("ALTER TABLE `alerts` ADD COLUMN `regionId` INTEGER")
        db.execSQL("ALTER TABLE `alerts` ADD COLUMN `timestamp` INTEGER")
        db.execSQL("ALTER TABLE `alerts` ADD COLUMN `isRead` INTEGER NOT NULL DEFAULT 0")
    }
}