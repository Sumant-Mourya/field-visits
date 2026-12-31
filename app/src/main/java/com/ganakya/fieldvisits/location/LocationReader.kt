package com.ganakya.fieldvisits.location

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.os.CancellationSignal
import android.os.SystemClock
import androidx.core.content.ContextCompat
import androidx.core.location.LocationCompat
import androidx.core.location.LocationManagerCompat
import com.ganakya.fieldvisits.data.VisitLocation
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume
import kotlin.math.abs
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

/** Why there is no location for the visit yet. Each one tells the agent what to do about it. */
enum class LocationProblem {
    /** The agent has not allowed the app to use location. */
    NO_PERMISSION,

    /** Location is switched off in the phone's settings. */
    LOCATION_OFF,

    /** Only "approximate" location is allowed (Android 12+), which is about 2 km out. */
    PRECISE_NEEDED,

    /** No fix in time, usually indoors. GPS still works without mobile signal. */
    NO_FIX,

    /** The fix is too vague to show the agent was at the shop, e.g. a mobile-mast fix indoors. */
    NOT_PRECISE,

    /** The fix came from a fake-GPS app (any app chosen as the mock location app in Developer options). */
    MOCKED,

    /** The phone's clock disagrees with GPS time, so the visit's time could be faked. */
    CLOCK_WRONG,
    ;

    /** Signs of faking rather than bad luck: they block the camera and saving until they're fixed. */
    val isTampering: Boolean get() = this == MOCKED || this == CLOCK_WRONG
}

/**
 * The rules a fix must pass to count as proof of where the agent was. Plain Kotlin, so they are
 * unit-tested (LocationRulesTest).
 */
object LocationRules {
    /** Worse than this, the fix could be from down the street, or from home off a mobile mast. */
    const val MAX_ACCURACY_M = 100f

    /** Older than this, a fix is not where the agent is now. */
    const val MAX_AGE_MS = 2 * 60_000L

    /** GPS time comes from the satellites. If the phone's clock is further off, it was changed. */
    const val MAX_CLOCK_DRIFT_MS = 10 * 60_000L

    data class Fix(
        val isMock: Boolean,
        val accuracyMeters: Float,
        val ageMs: Long,
        /** The fix's own time: GPS time for a GPS fix. */
        val time: Long,
        val fromGps: Boolean,
    )

    fun check(fix: Fix, phoneTime: Long): LocationProblem? = when {
        fix.isMock -> LocationProblem.MOCKED
        fix.fromGps && abs(fix.time - phoneTime) > MAX_CLOCK_DRIFT_MS -> LocationProblem.CLOCK_WRONG
        fix.ageMs > MAX_AGE_MS -> LocationProblem.NO_FIX
        fix.accuracyMeters > MAX_ACCURACY_M -> LocationProblem.NOT_PRECISE
        else -> null
    }

    /**
     * How long a good network fix waits for GPS to come up with one. GPS is preferred: it is
     * usually more precise, and its time can be checked against the phone's clock.
     */
    val GPS_GRACE: Duration = 5.seconds

    /** A fix after [check]: where it is, whether it came from GPS, and what's wrong with it, if anything. */
    data class Candidate(val location: VisitLocation, val fromGps: Boolean, val problem: LocationProblem?)

    /**
     * Decides early from the fixes so far, or returns null to keep waiting: faking seen anywhere
     * wins, then a good GPS fix. A good network fix waits, since GPS may still come.
     */
    fun pick(candidates: List<Candidate>): LocationResult? {
        for (tampering in listOf(LocationProblem.MOCKED, LocationProblem.CLOCK_WRONG)) {
            if (candidates.any { it.problem == tampering }) return LocationResult.Failed(tampering)
        }
        return candidates.firstOrNull { it.fromGps && it.problem == null }?.let { LocationResult.Found(it.location) }
    }

    /** Decides once no more fixes are coming: as [pick], else the most precise good fix, else why not. */
    fun settle(candidates: List<Candidate>): LocationResult {
        pick(candidates)?.let { return it }
        candidates.filter { it.problem == null }.minByOrNull { it.location.accuracyMeters }
            ?.let { return LocationResult.Found(it.location) }
        val vague = candidates.any { it.problem == LocationProblem.NOT_PRECISE }
        return LocationResult.Failed(if (vague) LocationProblem.NOT_PRECISE else LocationProblem.NO_FIX)
    }

    /**
     * Asks every source at once and decides as their fixes come in. A good GPS fix is taken at
     * once. A good network fix is taken if GPS has nothing within [gpsGrace] of it, which is what
     * makes logging work indoors. After [timeout], the best fix so far is used. Plain coroutines,
     * so the timing is unit-tested with virtual time.
     */
    suspend fun firstGoodFix(
        sources: List<suspend () -> Candidate?>,
        timeout: Duration,
        gpsGrace: Duration = GPS_GRACE,
    ): LocationResult = coroutineScope {
        val events = Channel<Event>(Channel.UNLIMITED)
        sources.forEach { source -> launch { events.send(Event.Answer(source())) } }
        val candidates = mutableListOf<Candidate>()
        var answered = 0
        var graceStarted = false
        var graceOver = false

        val result = withTimeoutOrNull(timeout) {
            var decision: LocationResult? = if (sources.isEmpty()) settle(candidates) else null
            while (decision == null) {
                when (val event = events.receive()) {
                    is Event.Answer -> {
                        answered++
                        val candidate = event.candidate
                        if (candidate != null) {
                            candidates += candidate
                            if (!graceStarted && !candidate.fromGps && candidate.problem == null) {
                                graceStarted = true
                                this@coroutineScope.launch {
                                    delay(gpsGrace)
                                    events.send(Event.GraceOver)
                                }
                            }
                        }
                    }
                    Event.GraceOver -> graceOver = true
                }
                val noMoreComing = answered == sources.size || graceOver
                decision = if (noMoreComing) settle(candidates) else pick(candidates)
            }
            decision
        } ?: settle(candidates)

        // Stop the location requests still running: the decision is made.
        coroutineContext.cancelChildren()
        result
    }

    private sealed interface Event {
        data class Answer(val candidate: Candidate?) : Event
        data object GraceOver : Event
    }
}

sealed interface LocationResult {
    data class Found(val location: VisitLocation) : LocationResult
    data class Failed(val problem: LocationProblem) : LocationResult
}

/**
 * Takes one fresh fix for the visit. GPS and the network provider (Wi-Fi and mobile masts) are
 * asked at the same time, because indoors GPS often gets nothing while Wi-Fi location is good to
 * 20–50 m. Every fix is checked against [LocationRules]: not from a fake-GPS app, precise, recent,
 * and with the phone's clock agreeing with GPS time. [LocationRules.firstGoodFix] decides which
 * fix to take.
 *
 * It uses the platform LocationManager rather than Google Play services, so it also works on
 * phones without them. It never falls back to a "last known" location: a fix from earlier in the
 * day, somewhere else, is exactly what a faked visit would use.
 */
class LocationReader(private val context: Context) {

    private val manager: LocationManager? = context.getSystemService(LocationManager::class.java)

    fun hasPermission(): Boolean = isGranted(Manifest.permission.ACCESS_FINE_LOCATION) ||
        isGranted(Manifest.permission.ACCESS_COARSE_LOCATION)

    suspend fun current(timeout: Duration = 30.seconds): LocationResult {
        if (!hasPermission()) return LocationResult.Failed(LocationProblem.NO_PERMISSION)
        if (!isGranted(Manifest.permission.ACCESS_FINE_LOCATION)) {
            return LocationResult.Failed(LocationProblem.PRECISE_NEEDED)
        }
        val manager = manager ?: return LocationResult.Failed(LocationProblem.LOCATION_OFF)
        if (!LocationManagerCompat.isLocationEnabled(manager)) {
            return LocationResult.Failed(LocationProblem.LOCATION_OFF)
        }
        val providers = listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)
            .filter { manager.isProviderEnabled(it) }
        if (providers.isEmpty()) return LocationResult.Failed(LocationProblem.LOCATION_OFF)

        val sources = providers.map { provider -> suspend { fixFrom(manager, provider)?.let(::toCandidate) } }
        return LocationRules.firstGoodFix(sources, timeout)
    }

    /** One fresh fix from [provider], or null if it has none (the platform gives up after 30 s). */
    @SuppressLint("MissingPermission") // current() checks the permission first.
    private suspend fun fixFrom(manager: LocationManager, provider: String): Location? =
        suspendCancellableCoroutine { continuation ->
            val signal = CancellationSignal()
            continuation.invokeOnCancellation { signal.cancel() }
            LocationManagerCompat.getCurrentLocation(
                manager,
                provider,
                signal,
                ContextCompat.getMainExecutor(context),
            ) { location -> continuation.resume(location) }
        }

    private fun toCandidate(fix: Location): LocationRules.Candidate {
        val fromGps = fix.provider == LocationManager.GPS_PROVIDER
        val problem = LocationRules.check(
            LocationRules.Fix(
                isMock = LocationCompat.isMock(fix),
                accuracyMeters = if (fix.hasAccuracy()) fix.accuracy else Float.MAX_VALUE,
                ageMs = (SystemClock.elapsedRealtimeNanos() - fix.elapsedRealtimeNanos) / 1_000_000,
                time = fix.time,
                fromGps = fromGps,
            ),
            phoneTime = System.currentTimeMillis(),
        )
        val location = VisitLocation(
            latitude = fix.latitude,
            longitude = fix.longitude,
            accuracyMeters = fix.accuracy,
            // The fix's own time (GPS time for a GPS fix), not the phone's clock, which the agent
            // could change.
            capturedAt = fix.time,
        )
        return LocationRules.Candidate(location, fromGps, problem)
    }

    private fun isGranted(permission: String) =
        ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED
}
