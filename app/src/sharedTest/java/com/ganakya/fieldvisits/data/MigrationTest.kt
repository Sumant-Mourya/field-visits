package com.ganakya.fieldvisits.data

import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Visits saved before location and accounts were added must survive the upgrade, with neither. */
@RunWith(AndroidJUnit4::class)
class MigrationTest {

    private val name = "migration-test.db"

    @get:Rule
    val helper = MigrationTestHelper(InstrumentationRegistry.getInstrumentation(), AppDatabase::class.java)

    @Test
    fun aVersion1VisitIsKeptWhenUpgradingToVersion3() = runTest {
        helper.createDatabase(name, 1).apply {
            execSQL(
                """INSERT INTO visits (id, shopName, outcome, note, photoPath, createdAt, syncStatus, syncAttempts)
                   VALUES ('old', 'Gupta Kirana', 'FOLLOW_UP', 'Come back Monday', NULL, 1000, 'SYNCED', 1)""",
            )
            close()
        }

        helper.runMigrationsAndValidate(name, 3, true).close()

        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val db = Room.databaseBuilder(context, AppDatabase::class.java, name).build()
        val visit = db.visitDao().get("old")!!
        assertEquals("Gupta Kirana", visit.shopName)
        assertEquals(SyncStatus.SYNCED, visit.syncStatus)
        assertNull(visit.location)
        assertEquals("nobody has been signed in yet", "", visit.agentId)
        db.close()
    }
}
