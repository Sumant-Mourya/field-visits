package com.ganakya.fieldvisits.data

import androidx.room.ColumnInfo
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import java.io.Serializable

/** How the visit went. Stored by name: reordering is safe, renaming needs a migration. */
enum class Outcome { ORDER_PLACED, FOLLOW_UP, NO_ORDER, SHOP_CLOSED }

/**
 * Where a visit is on its way to the server.
 *
 * PENDING -> SYNCING -> SYNCED
 *                    -> FAILED -> SYNCING -> ... (a passing problem: retried until it gets through)
 *                    -> REJECTED                 (the server refused it: not retried by itself)
 */
enum class SyncStatus { PENDING, SYNCING, SYNCED, FAILED, REJECTED }

@Entity(tableName = "visits", indices = [Index("createdAt"), Index("syncStatus"), Index("agentId")])
data class Visit(
    /**
     * Made on the phone (a UUID), so a visit has its id before it ever reaches the server.
     * The server uses it to recognise a retry, so the same visit is never stored twice.
     */
    @PrimaryKey val id: String,
    val shopName: String,
    val outcome: Outcome,
    val note: String,
    /**
     * Absolute path of the shop-front photo in app storage. Every new visit has one (taken with the
     * camera, never picked from the gallery); it is null only for visits logged before it was required.
     */
    val photoPath: String?,
    /** Where the phone was when the photo was taken. Null only for visits logged before version 2. */
    @Embedded(prefix = "location_") val location: VisitLocation? = null,
    val createdAt: Long,
    val syncStatus: SyncStatus = SyncStatus.PENDING,
    val syncAttempts: Int = 0,
    val lastSyncError: String? = null,
    val syncedAt: Long? = null,
    /**
     * The account that logged it. A phone can be shared, and a visit must never be shown to, or
     * sent as, anyone else. Empty only for visits logged before version 3, when there were no accounts.
     */
    @ColumnInfo(defaultValue = "") val agentId: String = "",
)

/**
 * A fix taken on the phone at the moment the shop photo was taken: GPS, which needs no mobile
 * signal, or Wi-Fi/network location indoors. Serializable so the form can keep it across Android killing the app.
 */
data class VisitLocation(
    val latitude: Double,
    val longitude: Double,
    /** Radius in metres within which the phone is 68% likely to be. */
    val accuracyMeters: Float,
    /** When the fix was taken (epoch millis). */
    val capturedAt: Long,
) : Serializable
