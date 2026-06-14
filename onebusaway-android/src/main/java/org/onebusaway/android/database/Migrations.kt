package org.onebusaway.android.database

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("CREATE TABLE IF NOT EXISTS `alerts` (`id` TEXT NOT NULL, PRIMARY KEY(`id`))")
    }
}

val MIGRATION_2_3 = object : Migration(2, 3) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE `surveys` ADD COLUMN `draft_answers` TEXT")
        db.execSQL("ALTER TABLE `surveys` ADD COLUMN `draft_bottom_sheet_answers` TEXT")
        db.execSQL("ALTER TABLE `surveys` ADD COLUMN `update_survey_path` TEXT")
    }
}