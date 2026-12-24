package com.fieldvisits.app

import android.content.Context
import androidx.work.WorkManager
import com.fieldvisits.app.data.AppDatabase
import com.fieldvisits.app.data.AppPreferences
import com.fieldvisits.app.data.PhotoStore
import com.fieldvisits.app.data.VisitRepository
import com.fieldvisits.app.location.LocationReader
import com.fieldvisits.app.sync.ConnectivityObserver
import com.fieldvisits.app.sync.FakeServerSettingsStore
import com.fieldvisits.app.sync.FakeVisitApi
import com.fieldvisits.app.sync.SyncEngine
import com.fieldvisits.app.sync.SyncScheduler

/**
 * Builds the app's objects once and wires them together. Hand-written on purpose: with this few
 * classes a DI framework would add more to read than it saves.
 */
class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    private val database = AppDatabase.build(appContext)

    val preferences = AppPreferences(appContext)

    val serverSettings = FakeServerSettingsStore(appContext)
    val fakeApi = FakeVisitApi(settings = { serverSettings.settings.value })
    val syncScheduler = SyncScheduler(WorkManager.getInstance(appContext))
    val connectivity = ConnectivityObserver(appContext)
    val photoStore = PhotoStore(appContext)
    val locationReader = LocationReader(appContext)
    val repository = VisitRepository(database.visitDao(), syncScheduler)
    val syncEngine = SyncEngine(store = repository, api = fakeApi)

    /**
     * Photos from forms that were never saved (Android killed the app, or the agent walked away)
     * would otherwise pile up. Anything a day old that no visit points to goes.
     */
    suspend fun deleteUnusedPhotos() {
        photoStore.deleteUnused(used = repository.photoPaths(), olderThan = System.currentTimeMillis() - ONE_DAY_MS)
    }

    private companion object {
        const val ONE_DAY_MS = 24 * 60 * 60 * 1000L
    }
}
