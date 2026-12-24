package com.fieldvisits.app.data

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

    @Query("SELECT * FROM visits WHERE createdAt >= :fromMillis AND createdAt < :toMillis ORDER BY createdAt DESC")
    fun observeBetween(fromMillis: Long, toMillis: Long): Flow<List<Visit>>

    /** Visits from before [beforeMillis] that haven't reached the server, newest first. */
    @Query("SELECT * FROM visits WHERE createdAt < :beforeMillis AND syncStatus != 'SYNCED' ORDER BY createdAt DESC")
    fun observeNotSyncedBefore(beforeMillis: Long): Flow<List<Visit>>

    /**
     * Everything still to send, oldest first. A row still marked SYNCING here was cut off when the
     * process died mid-upload, so it is sent again (the server de-duplicates by id). REJECTED rows
     * wait for the agent to send them again.
     */
    @Query("SELECT * FROM visits WHERE syncStatus NOT IN ('SYNCED', 'REJECTED') ORDER BY createdAt ASC")
    suspend fun unsynced(): List<Visit>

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
