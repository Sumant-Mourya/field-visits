package com.fieldvisits.app.data

import com.fieldvisits.app.sync.SyncScheduler
import com.fieldvisits.app.sync.SyncStore
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID

/**
 * The one place the app reads and writes visits. Every write goes to the database on the phone
 * first; the server only ever gets a copy, later, through [SyncScheduler].
 */
class VisitRepository(
    private val dao: VisitDao,
    private val scheduler: SyncScheduler,
    private val now: () -> Long = System::currentTimeMillis,
) : SyncStore {

    /** Today's visits, newest first. Rolls over to the new day at midnight while the app is open. */
    @OptIn(ExperimentalCoroutinesApi::class)
    fun observeToday(zone: ZoneId = ZoneId.systemDefault()): Flow<List<Visit>> =
        todayChanges(zone).flatMapLatest { today ->
            dao.observeBetween(today.startMillis(zone), today.plusDays(1).startMillis(zone))
        }

    /**
     * Visits from earlier days that still haven't synced. Today's list alone would hide them, while
     * they are still waiting on the phone.
     */
    fun observeEarlierNotSynced(zone: ZoneId = ZoneId.systemDefault()): Flow<List<Visit>> =
        todayChanges(zone).flatMapLatest { today -> dao.observeNotSyncedBefore(today.startMillis(zone)) }

    suspend fun logVisit(
        shopName: String,
        outcome: Outcome,
        note: String,
        photoPath: String,
        location: VisitLocation,
    ): Visit {
        val visit = Visit(
            id = UUID.randomUUID().toString(),
            shopName = shopName.trim(),
            outcome = outcome,
            note = note.trim(),
            photoPath = photoPath,
            location = location,
            createdAt = now(),
        )
        dao.insert(visit)
        scheduler.syncNow()
        return visit
    }

    override suspend fun unsynced(): List<Visit> = dao.unsynced()
    override suspend fun markSyncing(id: String) = dao.markSyncing(id)
    override suspend fun markSynced(id: String, at: Long) = dao.markSynced(id, at)
    override suspend fun markFailed(id: String, error: String) = dao.markFailed(id, error)
    override suspend fun markRejected(id: String, error: String) = dao.markRejected(id, error)
    override suspend fun markPending(id: String) = dao.markPending(id)

    /** Sends a visit the server refused once more, e.g. after the server side was fixed. */
    suspend fun resend(id: String) {
        dao.resend(id)
        scheduler.syncNow()
    }

    suspend fun photoPaths(): Set<String> = dao.photoPaths().toSet()
}

private fun LocalDate.startMillis(zone: ZoneId): Long = atStartOfDay(zone).toInstant().toEpochMilli()

/** Emits today's date, then the new date each midnight. */
private fun todayChanges(zone: ZoneId): Flow<LocalDate> = flow {
    while (true) {
        val today = LocalDate.now(zone)
        emit(today)
        val untilMidnight = today.plusDays(1).startMillis(zone) - System.currentTimeMillis()
        delay(untilMidnight.coerceAtLeast(1_000))
    }
}
