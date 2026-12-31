package com.ganakya.fieldvisits.sync

import com.ganakya.fieldvisits.data.Visit
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import kotlin.random.Random

/** How the fake server misbehaves. */
data class FakeServerSettings(
    val offline: Boolean = false,
    val failureRate: Float = 0.3f,
    val latencyMs: Long = 700,
)

/**
 * A stand-in for the real backend, for testing the sync rules. It behaves like a field network:
 *
 * - With "no signal" switched on, every request fails before it reaches the server.
 * - At [FakeServerSettings.failureRate], a request fails in one of two ways: the server answers
 *   503, or the server saves the visit but the reply is lost on the way back. The second case is
 *   why uploads are keyed by visit id: the retry must not store the visit a second time.
 *
 * - With [rejectNextUpload], the next request is refused with a 400, as a server that finds the
 *   visit invalid would. That visit is not retried by itself.
 *
 * It keeps what it received in memory only.
 */
class FakeVisitApi(
    private val settings: () -> FakeServerSettings,
    private val random: Random = Random.Default,
) : VisitApi {

    private val received = ConcurrentHashMap<String, Visit>()
    private val _receivedCount = MutableStateFlow(0)

    /** How many different visits the server holds. */
    val receivedCount: StateFlow<Int> = _receivedCount.asStateFlow()

    private val _rejectNext = MutableStateFlow(false)

    /** True while the next upload is set to be refused. */
    val rejectNext: StateFlow<Boolean> = _rejectNext.asStateFlow()

    fun rejectNextUpload(reject: Boolean) {
        _rejectNext.value = reject
    }

    override suspend fun upload(visit: Visit) {
        val current = settings()
        delay(current.latencyMs + if (visit.photoPath != null) PHOTO_UPLOAD_MS else 0)
        if (current.offline) throw IOException("No signal")
        if (_rejectNext.compareAndSet(true, false)) throw ServerException(400)
        if (random.nextFloat() < current.failureRate) {
            if (random.nextBoolean()) throw ServerException(503)
            store(visit)
            throw IOException("Connection dropped before the server replied")
        }
        store(visit)
    }

    private fun store(visit: Visit) {
        received[visit.id] = visit
        _receivedCount.value = received.size
    }

    private companion object {
        const val PHOTO_UPLOAD_MS = 600L
    }
}
