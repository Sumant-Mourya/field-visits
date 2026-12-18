package com.fieldvisits.app

import android.content.Context
import androidx.work.WorkManager
import com.fieldvisits.app.data.AppDatabase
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

    val serverSettings = FakeServerSettingsStore(appContext)
    val fakeApi = FakeVisitApi(settings = { serverSettings.settings.value })
    val syncScheduler = SyncScheduler(WorkManager.getInstance(appContext))
    val connectivity = ConnectivityObserver(appContext)
    val photoStore = PhotoStore(appContext)
    val locationReader = LocationReader(appContext)
    val repository = VisitRepository(database.visitDao(), syncScheduler)
    val syncEngine = SyncEngine(store = repository, api = fakeApi)
}
