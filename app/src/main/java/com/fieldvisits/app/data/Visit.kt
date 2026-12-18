package com.fieldvisits.app.data

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/** How the visit went. Stored by name: reordering is safe, renaming needs a migration. */
enum class Outcome { ORDER_PLACED, FOLLOW_UP, NO_ORDER, SHOP_CLOSED }

/**
 * Where a visit is on its way to the server.
 *
 * PENDING -> SYNCING -> SYNCED
 *                    -> FAILED -> SYNCING -> ... (retried until it gets through)
 */
enum class SyncStatus { PENDING, SYNCING, SYNCED, FAILED }

@Entity(tableName = "visits", indices = [Index("createdAt"), Index("syncStatus")])
data class Visit(
    /**
     * Made on the phone (a UUID), so a visit has its id before it ever reaches the server.
     * The server uses it to recognise a retry, so the same visit is never stored twice.
     */
    @PrimaryKey val id: String,
    val shopName: String,
    val outcome: Outcome,
    val note: String,
    /** Absolute path of the shop-front photo in app storage, if one was taken. */
    val photoPath: String?,
    val createdAt: Long,
    val syncStatus: SyncStatus = SyncStatus.PENDING,
    val syncAttempts: Int = 0,
    val lastSyncError: String? = null,
    val syncedAt: Long? = null,
)
