package com.ganakya.fieldvisits

import android.app.Application
import com.ganakya.fieldvisits.update.GooglePlay
import com.ganakya.fieldvisits.update.PlayStore
import com.ganakya.fieldvisits.update.UpdateMemory
import com.ganakya.fieldvisits.update.watchForCrashes
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

open class FieldVisitsApp : Application() {

    lateinit var container: AppContainer
        private set

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override fun onCreate() {
        super.onCreate()
        watchForCrashes(UpdateMemory(this)) // first, so that it covers everything after it
        container = AppContainer(this, appScope, playStore())
        appScope.launch { container.syncWhenAgentSignsIn() }
        appScope.launch { container.deleteUnusedPhotos() }
    }

    protected open fun playStore(): PlayStore = GooglePlay(this)
}
