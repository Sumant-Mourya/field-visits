package com.ganakya.fieldvisits.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface VisitDao {

    @Insert
    suspend fun insert(visit: Visit)

    @Query("SELECT * FROM visits WHERE id = :id")
    suspend fun get(id: String): Visit?

    @Query(
        "SELECT * FROM visits WHERE agentId = :agentId AND createdAt >= :fromMillis AND createdAt < :toMillis " +
            "ORDER BY createdAt DESC",
    )
    fun observeBetween(agentId: String, fromMillis: Long, toMillis: Long): Flow<List<Visit>>

    /** Visits from before [beforeMillis] that haven't reached the server, newest first. */
    @Query(
        "SELECT * FROM visits WHERE agentId = :agentId AND createdAt < :beforeMillis AND syncStatus != 'SYNCED' " +
            "ORDER BY createdAt DESC",
    )
    fun observeNotSyncedBefore(agentId: String, beforeMillis: Long): Flow<List<Visit>>

    @Query("SELECT COUNT(*) FROM visits WHERE agentId = :agentId AND syncStatus != 'SYNCED'")
    suspend fun countNotSynced(agentId: String): Int

    /**
     * Visits from before there were accounts become this agent's, and are sent for real: until then
     * they only ever reached the demo server inside the app. The few with no photo or location,
     * from the very first version, can't be sent and stay out.
     */
    @Query(
        "UPDATE visits SET agentId = :agentId, syncStatus = 'PENDING', syncAttempts = 0, lastSyncError = NULL, " +
            "syncedAt = NULL WHERE agentId = '' AND photoPath IS NOT NULL AND location_latitude IS NOT NULL",
    )
    suspend fun adoptVisitsWithoutAgent(agentId: String)

    @Query("DELETE FROM visits WHERE agentId = :agentId")
    suspend fun deleteAll(agentId: String)

    /**
     * Everything still to send, oldest first. A row still marked SYNCING here was cut off when the
     * process died mid-upload, so it is sent again (the server de-duplicates by id). REJECTED rows
     * wait for the agent to send them again.
     */
    @Query(
        "SELECT * FROM visits WHERE agentId = :agentId AND syncStatus NOT IN ('SYNCED', 'REJECTED') " +
            "ORDER BY createdAt ASC",
    )
    suspend fun unsynced(agentId: String): List<Visit>

    @Query("UPDATE visits SET syncStatus = 'SYNCING' WHERE id = :id")
    suspend fun markSyncing(id: String)

    @Query(
        "UPDATE visits SET syncStatus = 'SYNCED', syncAttempts = syncAttempts + 1, " +
            "lastSyncError = NULL, syncedAt = :at WHERE id = :id",
    )
    suspend fun markSynced(id: String, at: Long)

    @Query(
        "UPDATE visits SET syncStatus = 'FAILED', syncAttempts = syncAttempts + 1, " +
            "lastSyncError = :error WHERE id = :id",
    )
    suspend fun markFailed(id: String, error: String)

    @Query(
        "UPDATE visits SET syncStatus = 'REJECTED', syncAttempts = syncAttempts + 1, " +
            "lastSyncError = :error WHERE id = :id",
    )
    suspend fun markRejected(id: String, error: String)

    @Query("UPDATE visits SET syncStatus = 'PENDING' WHERE id = :id AND syncStatus = 'SYNCING'")
    suspend fun markPending(id: String)

    /** The agent asked to send a rejected visit again. */
    @Query("UPDATE visits SET syncStatus = 'PENDING' WHERE id = :id AND syncStatus = 'REJECTED'")
    suspend fun resend(id: String)

    /** Every photo a visit still points to, so other files in the photo folder can be removed. */
    @Query("SELECT photoPath FROM visits WHERE photoPath IS NOT NULL")
    suspend fun photoPaths(): List<String>
}
