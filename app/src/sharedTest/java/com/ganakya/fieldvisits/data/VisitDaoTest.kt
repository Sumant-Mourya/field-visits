package com.ganakya.fieldvisits.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Runs on a device or emulator: checks the real SQLite file and the SQL in VisitDao. */
@RunWith(AndroidJUnit4::class)
class VisitDaoTest {

    private val context: Context = ApplicationProvider.getApplicationContext()

    @Test
    fun aVisitIsStillThereAfterTheDatabaseIsClosedAndReopened() = runTest {
        val name = "restart-test.db"
        context.deleteDatabase(name)
        val visit = visit("a", createdAt = 1_000)

        Room.databaseBuilder(context, AppDatabase::class.java, name).build().apply {
            visitDao().insert(visit)
            close()
        }
        val reopened = Room.databaseBuilder(context, AppDatabase::class.java, name).build()

        assertEquals(visit, reopened.visitDao().get("a"))
        reopened.close()
        context.deleteDatabase(name)
    }

    @Test
    fun syncStateMovesFromFailedToSynced() = runTest {
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        val dao = db.visitDao()
        dao.insert(visit("a", createdAt = 1_000))

        dao.markSyncing("a")
        dao.markFailed("a", "No signal")
        with(dao.get("a")!!) {
            assertEquals(SyncStatus.FAILED, syncStatus)
            assertEquals(1, syncAttempts)
            assertEquals("No signal", lastSyncError)
        }
        assertEquals(listOf("a"), dao.unsynced(AGENT).map { it.id })

        dao.markSyncing("a")
        dao.markSynced("a", at = 5_000)
        with(dao.get("a")!!) {
            assertEquals(SyncStatus.SYNCED, syncStatus)
            assertEquals(2, syncAttempts)
            assertNull(lastSyncError)
            assertEquals(5_000L, syncedAt)
        }
        assertTrue(dao.unsynced(AGENT).isEmpty())
        db.close()
    }

    @Test
    fun aRejectedVisitWaitsUntilItIsSentAgain() = runTest {
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        val dao = db.visitDao()
        dao.insert(visit("a", createdAt = 1_000))

        dao.markSyncing("a")
        dao.markRejected("a", "Server error (400)")
        assertEquals(SyncStatus.REJECTED, dao.get("a")!!.syncStatus)
        assertTrue(dao.unsynced(AGENT).isEmpty())

        dao.resend("a")
        assertEquals(listOf("a"), dao.unsynced(AGENT).map { it.id })
        db.close()
    }

    @Test
    fun observeBetweenReturnsOnlyThatDayNewestFirst() = runTest {
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        val dao = db.visitDao()
        dao.insert(visit("yesterday", createdAt = 500))
        dao.insert(visit("morning", createdAt = 1_000))
        dao.insert(visit("evening", createdAt = 1_900))
        dao.insert(visit("tomorrow", createdAt = 2_000))

        val today = dao.observeBetween(AGENT, fromMillis = 1_000, toMillis = 2_000).first()

        assertEquals(listOf("evening", "morning"), today.map { it.id })
        db.close()
    }

    @Test
    fun earlierVisitsThatHaveNotSyncedAreFound() = runTest {
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        val dao = db.visitDao()
        dao.insert(visit("old-synced", createdAt = 100))
        dao.insert(visit("old-waiting", createdAt = 200))
        dao.insert(visit("old-rejected", createdAt = 300))
        dao.insert(visit("today", createdAt = 1_500))
        dao.markSynced("old-synced", at = 150)
        dao.markRejected("old-rejected", error = "HTTP 400")

        val earlier = dao.observeNotSyncedBefore(AGENT, beforeMillis = 1_000).first()

        assertEquals(listOf("old-rejected", "old-waiting"), earlier.map { it.id })
        db.close()
    }

    @Test
    fun anotherAgentsVisitsAreNeitherShownNorSent() = runTest {
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        val dao = db.visitDao()
        dao.insert(visit("mine", createdAt = 1_000))
        dao.insert(visit("theirs", createdAt = 1_000).copy(agentId = "someone-else"))

        assertEquals(listOf("mine"), dao.unsynced(AGENT).map { it.id })
        assertEquals(listOf("mine"), dao.observeBetween(AGENT, fromMillis = 0, toMillis = 2_000).first().map { it.id })
        assertEquals(1, dao.countNotSynced(AGENT))

        dao.deleteAll(AGENT)
        assertEquals(listOf("theirs"), dao.unsynced("someone-else").map { it.id })
        db.close()
    }

    @Test
    fun visitsFromBeforeAccountsGoToTheFirstAgentToSignIn() = runTest {
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        val dao = db.visitDao()
        val old = visit("old", createdAt = 1_000).copy(agentId = "", syncStatus = SyncStatus.SYNCED)
        dao.insert(old)
        dao.insert(old.copy(id = "no-photo", photoPath = null))
        dao.insert(old.copy(id = "no-location", location = null))

        dao.adoptVisitsWithoutAgent(AGENT)

        // Marked as synced only by the demo server of the time, so it still has to be sent.
        assertEquals(listOf("old"), dao.unsynced(AGENT).map { it.id })
        db.close()
    }

    private fun visit(id: String, createdAt: Long) = Visit(
        agentId = AGENT,
        id = id,
        shopName = "Shop $id",
        outcome = Outcome.FOLLOW_UP,
        note = "Owner asked to come back on Monday",
        photoPath = "/photos/$id.jpg",
        location = VisitLocation(latitude = 28.6139, longitude = 77.209, accuracyMeters = 8f, capturedAt = createdAt),
        createdAt = createdAt,
    )

    private companion object {
        const val AGENT = "agent-1"
    }
}
