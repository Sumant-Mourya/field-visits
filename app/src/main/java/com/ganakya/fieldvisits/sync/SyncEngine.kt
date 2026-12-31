package com.ganakya.fieldvisits.sync

import com.ganakya.fieldvisits.data.Visit
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.IOException
import kotlin.coroutines.cancellation.CancellationException

/** The part of local storage the sync engine needs. Room backs it in the app, a map in tests. */
interface SyncStore {
    suspend fun unsynced(): List<Visit>
    suspend fun markSyncing(id: String)
    suspend fun markSynced(id: String, at: Long)
    suspend fun markFailed(id: String, error: String)
    suspend fun markRejected(id: String, error: String)
    suspend fun markPending(id: String)
}

data class SyncResult(val synced: Int, val failed: Int, val skipped: Int, val rejected: Int = 0) {
    /**
     * Something is still only on the phone and may get through later, so the caller should try
     * again. Rejected visits don't count: retrying them would only drain the battery.
     */
    val needsRetry: Boolean get() = failed > 0 || skipped > 0
}

/**
 * Pushes every visit that is not on the server yet. Plain Kotlin with no Android types,
 * so the sync and retry rules are unit-tested on the JVM (see SyncEngineTest).
 *
 * Rules:
 * - Each visit is sent on its own, so one bad visit never blocks the rest.
 * - A server error marks that visit FAILED and moves on to the next.
 * - A refusal (a 4xx, see [ServerException.isPermanent]) marks it REJECTED: it is not retried by
 *   itself, because the same request gets the same answer. The agent can send it again.
 * - A lost connection marks that visit FAILED and stops: the rest would fail the same way.
 * - Retrying is safe: the server de-duplicates on the visit id.
 *
 * When to retry (back-off, waiting for a network) is up to the caller, SyncWorker.
 */
class SyncEngine(
    private val store: SyncStore,
    private val api: VisitApi,
    private val now: () -> Long = System::currentTimeMillis,
) {
    private val mutex = Mutex()

    suspend fun syncPending(): SyncResult {
        mutex.withLock {
            val attempted = mutableSetOf<String>()
            var synced = 0
            var failed = 0
            var rejected = 0
            // Loop rather than take one snapshot, so a visit logged during this run goes out too.
            while (true) {
                val batch = store.unsynced().filterNot { it.id in attempted }
                if (batch.isEmpty()) break
                for ((index, visit) in batch.withIndex()) {
                    attempted += visit.id
                    when (push(visit)) {
                        Push.SENT -> synced++
                        Push.FAILED -> failed++
                        Push.REJECTED -> rejected++
                        Push.NO_CONNECTION -> {
                            failed++
                            return SyncResult(synced, failed, skipped = batch.size - index - 1, rejected)
                        }
                    }
                }
            }
            return SyncResult(synced, failed, skipped = 0, rejected)
        }
    }

    private suspend fun push(visit: Visit): Push {
        store.markSyncing(visit.id)
        return try {
            api.upload(visit)
            store.markSynced(visit.id, now())
            Push.SENT
        } catch (e: CancellationException) {
            // The worker was stopped mid-upload. Put the visit back so it doesn't sit in "Syncing".
            withContext(NonCancellable) { store.markPending(visit.id) }
            throw e
        } catch (e: ServerException) {
            if (e.isPermanent) {
                store.markRejected(visit.id, e.message ?: "Rejected")
                Push.REJECTED
            } else {
                store.markFailed(visit.id, e.message ?: "Server error")
                Push.FAILED
            }
        } catch (e: IOException) {
            store.markFailed(visit.id, e.message ?: "No connection")
            Push.NO_CONNECTION
        } catch (e: Exception) {
            store.markFailed(visit.id, e.message ?: e.javaClass.simpleName)
            Push.FAILED
        }
    }

    private enum class Push { SENT, FAILED, REJECTED, NO_CONNECTION }
}
