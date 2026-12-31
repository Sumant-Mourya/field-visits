package com.ganakya.fieldvisits.data

import com.ganakya.fieldvisits.sync.SyncScheduler
import com.ganakya.fieldvisits.sync.SyncStore
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID

/**
 * The one place an agent's own visits are read and written. Every write goes to the database on the
 * phone first; the server gets its copy later, through [SyncScheduler].
 *
 * Everything here is for the agent who is signed in. If someone else signs in on the same phone,
 * the first agent's unsent visits wait until they are back.
 */
class VisitRepository(
    private val dao: VisitDao,
    private val scheduler: SyncScheduler,
    private val agentId: () -> String?,
    private val now: () -> Long = System::currentTimeMillis,
) : SyncStore {

    /** Today's visits, newest first. Rolls over to the new day at midnight while the app is open. */
    @OptIn(ExperimentalCoroutinesApi::class)
    fun observeToday(zone: ZoneId = ZoneId.systemDefault()): Flow<List<Visit>> =
        todayChanges(zone).flatMapLatest { today ->
            dao.observeBetween(agentId().orEmpty(), today.startMillis(zone), today.plusDays(1).startMillis(zone))
        }

    /**
     * Visits from earlier days that still haven't synced. Today's list alone would hide them, while
     * they are still waiting on the phone.
     */
    fun observeEarlierNotSynced(zone: ZoneId = ZoneId.systemDefault()): Flow<List<Visit>> =
        todayChanges(zone).flatMapLatest { today ->
            dao.observeNotSyncedBefore(agentId().orEmpty(), today.startMillis(zone))
        }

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
            agentId = checkNotNull(agentId()) { "Visits can only be logged when signed in" },
        )
        dao.insert(visit)
        scheduler.syncNow()
        return visit
    }

    override suspend fun unsynced(): List<Visit> = agentId()?.let { dao.unsynced(it) }.orEmpty()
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

    /** Visits only on this phone so far, including any the server refused. */
    suspend fun countNotSynced(): Int = agentId()?.let { dao.countNotSynced(it) } ?: 0

    /** Called when an agent signs in: visits from before there were accounts become theirs. */
    suspend fun adoptVisitsWithoutAgent(agentId: String) = dao.adoptVisitsWithoutAgent(agentId)

    /** Called when an agent deletes their account. */
    suspend fun deleteAll(agentId: String) = dao.deleteAll(agentId)
}

internal fun LocalDate.startMillis(zone: ZoneId): Long = atStartOfDay(zone).toInstant().toEpochMilli()

/** Emits today's date, then the new date each midnight. */
internal fun todayChanges(zone: ZoneId = ZoneId.systemDefault()): Flow<LocalDate> = flow {
    while (true) {
        val today = LocalDate.now(zone)
        emit(today)
        val untilMidnight = today.plusDays(1).startMillis(zone) - System.currentTimeMillis()
        delay(untilMidnight.coerceAtLeast(1_000))
    }
}
