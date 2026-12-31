package com.ganakya.fieldvisits.sync

import com.ganakya.fieldvisits.data.Outcome
import com.ganakya.fieldvisits.data.SyncStatus
import com.ganakya.fieldvisits.data.Visit
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

class SyncEngineTest {

    private val store = InMemorySyncStore()
    private val api = ScriptedApi()
    private val engine = SyncEngine(store, api, now = { SYNC_TIME })

    @Test
    fun `a pending visit is uploaded and marked synced`() = runTest {
        store.add(visit("a"))

        val result = engine.syncPending()

        assertEquals(SyncResult(synced = 1, failed = 0, skipped = 0), result)
        assertFalse(result.needsRetry)
        with(store["a"]) {
            assertEquals(SyncStatus.SYNCED, syncStatus)
            assertEquals(1, syncAttempts)
            assertEquals(SYNC_TIME, syncedAt)
        }
        assertEquals(listOf("a"), api.serverIds())
    }

    @Test
    fun `a server error marks the visit failed and asks for a retry`() = runTest {
        store.add(visit("a"))
        api.failNext(ServerException(503))

        val result = engine.syncPending()

        assertTrue(result.needsRetry)
        with(store["a"]) {
            assertEquals(SyncStatus.FAILED, syncStatus)
            assertEquals(1, syncAttempts)
            assertEquals("Server error (503)", lastSyncError)
        }
        assertTrue(api.serverIds().isEmpty())
    }

    @Test
    fun `a failed visit gets through on a later retry`() = runTest {
        store.add(visit("a"))
        api.failNext(IOException("No signal"), ServerException(503))

        assertTrue(engine.syncPending().needsRetry)
        assertTrue(engine.syncPending().needsRetry)
        val third = engine.syncPending()

        assertFalse(third.needsRetry)
        with(store["a"]) {
            assertEquals(SyncStatus.SYNCED, syncStatus)
            assertEquals(3, syncAttempts)
            assertNull(lastSyncError)
        }
    }

    @Test
    fun `a retry after a lost reply does not store the visit twice`() = runTest {
        store.add(visit("a"))
        api.loseNextReply() // the server saves the visit, then the connection drops

        engine.syncPending()
        assertEquals(SyncStatus.FAILED, store["a"].syncStatus)

        engine.syncPending()
        assertEquals(SyncStatus.SYNCED, store["a"].syncStatus)
        assertEquals(2, api.calls)
        assertEquals(listOf("a"), api.serverIds())
    }

    @Test
    fun `losing the connection stops the run and leaves the other visits untouched`() = runTest {
        store.add(visit("a", createdAt = 1))
        store.add(visit("b", createdAt = 2))
        store.add(visit("c", createdAt = 3))
        api.failNext(IOException("No signal"))

        val result = engine.syncPending()

        assertEquals(SyncResult(synced = 0, failed = 1, skipped = 2), result)
        assertTrue(result.needsRetry)
        assertEquals(1, api.calls)
        assertEquals(SyncStatus.FAILED, store["a"].syncStatus)
        assertEquals(SyncStatus.PENDING, store["b"].syncStatus)
        assertEquals(0, store["b"].syncAttempts)
        assertEquals(SyncStatus.PENDING, store["c"].syncStatus)
    }

    @Test
    fun `a server error on one visit does not hold back the others`() = runTest {
        store.add(visit("a", createdAt = 1))
        store.add(visit("b", createdAt = 2))
        store.add(visit("c", createdAt = 3))
        api.failNext(ServerException(500))

        val result = engine.syncPending()

        assertEquals(SyncResult(synced = 2, failed = 1, skipped = 0), result)
        assertEquals(SyncStatus.FAILED, store["a"].syncStatus)
        assertEquals(SyncStatus.SYNCED, store["b"].syncStatus)
        assertEquals(SyncStatus.SYNCED, store["c"].syncStatus)
    }

    @Test
    fun `visits are sent oldest first`() = runTest {
        store.add(visit("late", createdAt = 30))
        store.add(visit("early", createdAt = 10))
        store.add(visit("middle", createdAt = 20))

        engine.syncPending()

        assertEquals(listOf("early", "middle", "late"), api.serverIds())
    }

    @Test
    fun `synced visits are never sent again`() = runTest {
        store.add(visit("a", status = SyncStatus.SYNCED))

        val result = engine.syncPending()

        assertEquals(SyncResult(synced = 0, failed = 0, skipped = 0), result)
        assertEquals(0, api.calls)
    }

    @Test
    fun `a visit left in SYNCING by a killed app is sent again`() = runTest {
        store.add(visit("a", status = SyncStatus.SYNCING))

        engine.syncPending()

        assertEquals(SyncStatus.SYNCED, store["a"].syncStatus)
    }

    @Test
    fun `a visit logged during a run goes out in the same run`() = runTest {
        store.add(visit("a", createdAt = 1))
        api.onUpload = { sent -> if (sent.id == "a") store.add(visit("b", createdAt = 2)) }

        val result = engine.syncPending()

        assertEquals(2, result.synced)
        assertEquals(SyncStatus.SYNCED, store["b"].syncStatus)
    }

    @Test
    fun `a visit the server refuses is marked rejected and not retried`() = runTest {
        store.add(visit("bad", createdAt = 1))
        store.add(visit("good", createdAt = 2))
        api.failNext(ServerException(400))

        val result = engine.syncPending()

        assertEquals(SyncResult(synced = 1, failed = 0, skipped = 0, rejected = 1), result)
        assertFalse("retrying a refused visit only drains the battery", result.needsRetry)
        with(store["bad"]) {
            assertEquals(SyncStatus.REJECTED, syncStatus)
            assertEquals("Server error (400)", lastSyncError)
        }
        assertEquals(SyncStatus.SYNCED, store["good"].syncStatus)

        val callsBefore = api.calls
        engine.syncPending()
        assertEquals("a rejected visit waits for the agent", callsBefore, api.calls)
    }

    @Test
    fun `too many requests and timeouts are retried, not rejected`() = runTest {
        store.add(visit("a"))
        api.failNext(ServerException(429))

        assertTrue(engine.syncPending().needsRetry)
        assertEquals(SyncStatus.FAILED, store["a"].syncStatus)
        assertFalse(ServerException(408).isPermanent)
        assertFalse(ServerException(503).isPermanent)
        assertTrue(ServerException(422).isPermanent)
    }

    @Test
    fun `a rejected visit sent again by the agent gets through`() = runTest {
        store.add(visit("a"))
        api.failNext(ServerException(400))
        engine.syncPending()

        store.resend("a")
        val result = engine.syncPending()

        assertEquals(1, result.synced)
        assertEquals(SyncStatus.SYNCED, store["a"].syncStatus)
        assertEquals(2, store["a"].syncAttempts)
    }

    private companion object {
        const val SYNC_TIME = 42_000L
    }
}

internal fun visit(
    id: String,
    createdAt: Long = 0,
    status: SyncStatus = SyncStatus.PENDING,
) = Visit(
    id = id,
    shopName = "Shop $id",
    outcome = Outcome.ORDER_PLACED,
    note = "",
    photoPath = null,
    createdAt = createdAt,
    syncStatus = status,
)

/** Does what VisitDao's queries do, in memory. VisitDaoTest checks the real SQL on a device. */
internal class InMemorySyncStore : SyncStore {
    private val visits = linkedMapOf<String, Visit>()

    fun add(visit: Visit) {
        visits[visit.id] = visit
    }

    operator fun get(id: String): Visit = visits.getValue(id)

    override suspend fun unsynced() = visits.values
        .filter { it.syncStatus != SyncStatus.SYNCED && it.syncStatus != SyncStatus.REJECTED }
        .sortedBy { it.createdAt }

    override suspend fun markSyncing(id: String) = update(id) { it.copy(syncStatus = SyncStatus.SYNCING) }

    override suspend fun markSynced(id: String, at: Long) = update(id) {
        it.copy(syncStatus = SyncStatus.SYNCED, syncAttempts = it.syncAttempts + 1, lastSyncError = null, syncedAt = at)
    }

    override suspend fun markFailed(id: String, error: String) = update(id) {
        it.copy(syncStatus = SyncStatus.FAILED, syncAttempts = it.syncAttempts + 1, lastSyncError = error)
    }

    override suspend fun markRejected(id: String, error: String) = update(id) {
        it.copy(syncStatus = SyncStatus.REJECTED, syncAttempts = it.syncAttempts + 1, lastSyncError = error)
    }

    fun resend(id: String) = update(id) {
        if (it.syncStatus == SyncStatus.REJECTED) it.copy(syncStatus = SyncStatus.PENDING) else it
    }

    override suspend fun markPending(id: String) = update(id) {
        if (it.syncStatus == SyncStatus.SYNCING) it.copy(syncStatus = SyncStatus.PENDING) else it
    }

    private fun update(id: String, change: (Visit) -> Visit) {
        visits[id] = change(visits.getValue(id))
    }
}

/** A server whose failures are scripted call by call. */
internal class ScriptedApi : VisitApi {
    private val failures = ArrayDeque<Exception>()
    private val server = linkedMapOf<String, Visit>()
    private var loseReply = false

    var calls = 0
        private set
    var onUpload: (Visit) -> Unit = {}

    fun failNext(vararg errors: Exception) {
        failures.addAll(errors)
    }

    fun loseNextReply() {
        loseReply = true
    }

    fun serverIds(): List<String> = server.keys.toList()

    override suspend fun upload(visit: Visit) {
        calls++
        onUpload(visit)
        failures.removeFirstOrNull()?.let { throw it }
        server[visit.id] = visit
        if (loseReply) {
            loseReply = false
            throw IOException("Connection dropped before the server replied")
        }
    }
}
