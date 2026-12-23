package com.fieldvisits.app.location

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
import com.fieldvisits.app.data.VisitLocation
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
}

sealed interface LocationResult {
    data class Found(val location: VisitLocation) : LocationResult
    data class Failed(val problem: LocationProblem) : LocationResult
}

/**
 * Takes one fresh fix from the phone's own GPS (or the network provider if GPS is off), and only
 * returns it if it passes [LocationRules]: not from a fake-GPS app, precise, recent, and with the
 * phone's clock agreeing with GPS time.
 *
 * It uses the platform LocationManager rather than Google Play services, so it also works on
 * phones without them. It never falls back to a "last known" location: a fix from earlier in the
 * day, somewhere else, is exactly what a faked visit would use.
 */
class LocationReader(private val context: Context) {

    private val manager: LocationManager? = context.getSystemService(LocationManager::class.java)

    fun hasPermission(): Boolean = isGranted(Manifest.permission.ACCESS_FINE_LOCATION) ||
        isGranted(Manifest.permission.ACCESS_COARSE_LOCATION)

    @SuppressLint("MissingPermission") // Checked by hasPermission() first.
    suspend fun current(timeout: Duration = 30.seconds): LocationResult {
        if (!hasPermission()) return LocationResult.Failed(LocationProblem.NO_PERMISSION)
        if (!isGranted(Manifest.permission.ACCESS_FINE_LOCATION)) {
            return LocationResult.Failed(LocationProblem.PRECISE_NEEDED)
        }
        val manager = manager ?: return LocationResult.Failed(LocationProblem.LOCATION_OFF)
        if (!LocationManagerCompat.isLocationEnabled(manager)) {
            return LocationResult.Failed(LocationProblem.LOCATION_OFF)
        }
        val provider = when {
            manager.isProviderEnabled(LocationManager.GPS_PROVIDER) -> LocationManager.GPS_PROVIDER
            manager.isProviderEnabled(LocationManager.NETWORK_PROVIDER) -> LocationManager.NETWORK_PROVIDER
            else -> return LocationResult.Failed(LocationProblem.LOCATION_OFF)
        }

        val fix = withTimeoutOrNull(timeout) {
            suspendCancellableCoroutine<Location?> { continuation ->
                val signal = CancellationSignal()
                continuation.invokeOnCancellation { signal.cancel() }
                LocationManagerCompat.getCurrentLocation(
                    manager,
                    provider,
                    signal,
                    ContextCompat.getMainExecutor(context),
                ) { location -> continuation.resume(location) }
            }
        } ?: return LocationResult.Failed(LocationProblem.NO_FIX)

        val problem = LocationRules.check(
            LocationRules.Fix(
                isMock = LocationCompat.isMock(fix),
                accuracyMeters = if (fix.hasAccuracy()) fix.accuracy else Float.MAX_VALUE,
                ageMs = (SystemClock.elapsedRealtimeNanos() - fix.elapsedRealtimeNanos) / 1_000_000,
                time = fix.time,
                fromGps = fix.provider == LocationManager.GPS_PROVIDER,
            ),
            phoneTime = System.currentTimeMillis(),
        )
        if (problem != null) return LocationResult.Failed(problem)
        return LocationResult.Found(
            VisitLocation(
                latitude = fix.latitude,
                longitude = fix.longitude,
                accuracyMeters = fix.accuracy,
                // The fix's own time (GPS time for a GPS fix), not the phone's clock, which the
                // agent could change.
                capturedAt = fix.time,
            ),
        )
    }

    private fun isGranted(permission: String) =
        ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED
}
