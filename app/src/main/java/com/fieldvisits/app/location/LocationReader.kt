package com.fieldvisits.app.location

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.os.CancellationSignal
import androidx.core.content.ContextCompat
import androidx.core.location.LocationCompat
import androidx.core.location.LocationManagerCompat
import com.fieldvisits.app.data.VisitLocation
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

/** Why there is no location for the visit yet. Each one tells the agent what to do about it. */
enum class LocationProblem {
    /** The agent has not allowed the app to use location. */
    NO_PERMISSION,

    /** Location is switched off in the phone's settings. */
    LOCATION_OFF,

    /** No fix in time, usually indoors. GPS still works without mobile signal. */
    NO_FIX,

    /** The fix came from a mock-location app, so it can't be trusted. */
    MOCKED,
}

sealed interface LocationResult {
    data class Found(val location: VisitLocation) : LocationResult
    data class Failed(val problem: LocationProblem) : LocationResult
}

/**
 * Takes one fresh fix from the phone's own GPS (or the network provider if GPS is off).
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
        val manager = manager ?: return LocationResult.Failed(LocationProblem.LOCATION_OFF)
        if (!LocationManagerCompat.isLocationEnabled(manager)) {
            return LocationResult.Failed(LocationProblem.LOCATION_OFF)
        }
        val provider = when {
            isGranted(Manifest.permission.ACCESS_FINE_LOCATION) &&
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

        if (LocationCompat.isMock(fix)) return LocationResult.Failed(LocationProblem.MOCKED)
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
