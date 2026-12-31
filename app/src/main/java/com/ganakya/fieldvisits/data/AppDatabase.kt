package com.ganakya.fieldvisits.data

import android.content.Context
import androidx.room.AutoMigration
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

/**
 * Version 2 added the visit's location, and version 3 the account that logged it. The migrations
 * are generated from the schemas kept in app/schemas, and checked by MigrationTest, so visits saved
 * by an older version are kept on upgrade.
 */
@Database(
    entities = [Visit::class],
    version = 3,
    exportSchema = true,
    autoMigrations = [AutoMigration(from = 1, to = 2), AutoMigration(from = 2, to = 3)],
)
abstract class AppDatabase : RoomDatabase() {

    abstract fun visitDao(): VisitDao

    companion object {
        const val NAME = "field-visits.db"

        fun build(context: Context): AppDatabase =
            Room.databaseBuilder(context, AppDatabase::class.java, NAME).build()
    }
}
