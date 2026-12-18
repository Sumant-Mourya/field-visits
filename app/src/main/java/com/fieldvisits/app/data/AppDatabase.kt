package com.fieldvisits.app.data

import android.content.Context
import androidx.room.AutoMigration
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

/**
 * Version 2 added the visit's location. The migration is generated from the schemas kept in
 * app/schemas, and checked by MigrationTest, so visits saved by version 1 are kept on upgrade.
 */
@Database(
    entities = [Visit::class],
    version = 2,
    exportSchema = true,
    autoMigrations = [AutoMigration(from = 1, to = 2)],
)
abstract class AppDatabase : RoomDatabase() {

    abstract fun visitDao(): VisitDao

    companion object {
        const val NAME = "field-visits.db"

        fun build(context: Context): AppDatabase =
            Room.databaseBuilder(context, AppDatabase::class.java, NAME).build()
    }
}
