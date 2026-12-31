package com.ganakya.fieldvisits.cloud

import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.util.Log
import androidx.work.WorkManager
import androidx.work.testing.SynchronousExecutor
import androidx.work.testing.WorkManagerTestInitHelper
import coil.Coil
import coil.ImageLoader
import coil.util.DebugLogger
import com.ganakya.fieldvisits.FieldVisitsApp
import com.ganakya.fieldvisits.update.PlayStore
import com.google.firebase.FirebaseApp
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowNetworkCapabilities

/**
 * The real app, plus what Android does for it on a phone and Robolectric doesn't.
 *
 * Tests that use it need short names: Robolectric puts the name in the path of the app's files, and
 * Firestore's database doesn't open when that is longer than Windows allows (260 characters).
 */
class TestApp : FieldVisitsApp() {
    override fun onCreate() {
        // Each test is a fresh app, but Firebase would live on in the test process.
        FirebaseApp.clearInstancesForTest()
        WorkManagerTestInitHelper.initializeTestWorkManager(
            this,
            androidx.work.Configuration.Builder().setExecutor(SynchronousExecutor()).build(),
        )
        val manager = getSystemService(ConnectivityManager::class.java)
        val online = ShadowNetworkCapabilities.newInstance()
        shadowOf(online).addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        shadowOf(online).addCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
        shadowOf(manager).setNetworkCapabilities(manager.activeNetwork, online)
        // Photos that can be drawn into a test's picture, with each load in the test's log.
        Coil.setImageLoader(ImageLoader.Builder(this).allowHardware(false).logger(DebugLogger(Log.INFO)).build())
        super.onCreate()
    }

    /** The newer version that Google Play has for this phone. */
    @Volatile
    var versionOnPlay: Int? = null

    override fun playStore() = PlayStore { versionOnPlay }

    /** Runs the waiting sync job, as Android does once there is a network. */
    fun runSyncJob() {
        val driver = WorkManagerTestInitHelper.getTestDriver(this)!!
        WorkManager.getInstance(this).getWorkInfosForUniqueWork("sync-visits").get()
            .filterNot { it.state.isFinished }
            .forEach { driver.setAllConstraintsMet(it.id) }
    }
}
