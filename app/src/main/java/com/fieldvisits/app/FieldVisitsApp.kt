package com.fieldvisits.app

import android.app.Application

class FieldVisitsApp : Application() {

    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        // Anything left unsent from an earlier session goes out as soon as there is a network.
        container.syncScheduler.ensureScheduled()
    }
}
