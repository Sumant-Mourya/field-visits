package com.ganakya.fieldvisits.update

import android.content.Context
import android.util.Log
import com.google.android.play.core.appupdate.AppUpdateManager
import com.google.android.play.core.appupdate.AppUpdateManagerFactory
import com.google.android.play.core.install.model.UpdateAvailability
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull

/** What can be installed on this phone right now. */
fun interface PlayStore {
    /** The newer version that Google Play offers this phone, or null while there is none. */
    suspend fun offeredVersion(): Int?
}

/**
 * Asks the Play Store app on the phone. A new version reaches phones hours or days after it is
 * uploaded, and not all at once, so only Play itself knows.
 */
class GooglePlay(private val updates: AppUpdateManager) : PlayStore {

    constructor(context: Context) : this(AppUpdateManagerFactory.create(context))

    /** Also null when Play can't say: it doesn't answer, it isn't on this phone, or the app didn't come from it. */
    override suspend fun offeredVersion(): Int? = try {
        withTimeoutOrNull(10_000) { updates.appUpdateInfo.await() }
            ?.takeIf { it.updateAvailability() in OFFERED }
            ?.availableVersionCode()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.i("Updates", "Google Play can't tell about updates", e)
        null
    }

    private companion object {
        val OFFERED = setOf(UpdateAvailability.UPDATE_AVAILABLE, UpdateAvailability.DEVELOPER_TRIGGERED_UPDATE_IN_PROGRESS)
    }
}
