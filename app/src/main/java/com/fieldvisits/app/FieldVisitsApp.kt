package com.fieldvisits.app

import android.app.Application
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class FieldVisitsApp : Application() {

    lateinit var container: AppContainer
        private set

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        // Anything left unsent from an earlier session goes out as soon as there is a network.
        container.syncScheduler.ensureScheduled()
        appScope.launch { container.deleteUnusedPhotos() }
    }
}
