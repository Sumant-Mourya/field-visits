package com.ganakya.fieldvisits

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.work.WorkManager
import com.ganakya.fieldvisits.account.AccountRepository
import com.ganakya.fieldvisits.account.Member
import com.ganakya.fieldvisits.account.Role
import com.ganakya.fieldvisits.account.Session
import com.ganakya.fieldvisits.cloud.Cloud
import com.ganakya.fieldvisits.data.AppDatabase
import com.ganakya.fieldvisits.data.AppPreferences
import com.ganakya.fieldvisits.data.PhotoStore
import com.ganakya.fieldvisits.data.VisitRepository
import com.ganakya.fieldvisits.location.LocationReader
import com.ganakya.fieldvisits.sync.ConnectivityObserver
import com.ganakya.fieldvisits.sync.FirestoreVisitApi
import com.ganakya.fieldvisits.sync.SyncEngine
import com.ganakya.fieldvisits.sync.SyncScheduler
import com.ganakya.fieldvisits.team.CloudPhotos
import com.ganakya.fieldvisits.team.ReportFiles
import com.ganakya.fieldvisits.team.TeamRepository
import com.ganakya.fieldvisits.update.PlayStore
import com.ganakya.fieldvisits.update.UpdateMemory
import com.ganakya.fieldvisits.update.UpdateRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext

/**
 * Builds the app's objects once and wires them together. Hand-written on purpose: with this few
 * classes a DI framework would add more to read than it saves.
 */
class AppContainer(context: Context, appScope: CoroutineScope, playStore: PlayStore) {
    private val appContext = context.applicationContext

    private val database = AppDatabase.build(appContext)
    val cloud = Cloud(appContext)

    val preferences = AppPreferences(appContext)
    val accounts = AccountRepository(cloud, appScope)

    val updateMemory = UpdateMemory(appContext)
    val updates = UpdateRepository(cloud, updateMemory, playStore, accounts.session, appScope)

    val syncScheduler = SyncScheduler(WorkManager.getInstance(appContext))
    val connectivity = ConnectivityObserver(appContext)
    val photoStore = PhotoStore(appContext)
    val locationReader = LocationReader(appContext)
    val repository = VisitRepository(
        dao = database.visitDao(),
        scheduler = syncScheduler,
        agentId = { accounts.member?.takeIf { it.role == Role.AGENT }?.uid },
    )
    val syncEngine = SyncEngine(store = repository, api = FirestoreVisitApi(cloud, member = { accounts.member }))

    val team = TeamRepository(cloud)
    val cloudPhotos = CloudPhotos(appContext, cloud)
    val reportFiles = ReportFiles(appContext)

    /** Sends an agent's waiting visits whenever the app starts with them signed in, or they sign in. */
    suspend fun syncWhenAgentSignsIn() {
        var signedInHere = false
        accounts.session.collect { session ->
            when (session) {
                Session.Loading -> Unit
                is Session.SignedIn -> if (session.member.role == Role.AGENT) {
                    repository.adoptVisitsWithoutAgent(session.member.uid)
                    // Someone who just signed in shouldn't wait out a back-off from before.
                    if (signedInHere) syncScheduler.syncNow() else syncScheduler.ensureScheduled()
                    signedInHere = false
                }
                else -> signedInHere = true
            }
        }
    }

    /** Deletes the account, and then what this phone still held for it. */
    suspend fun deleteAccount(member: Member, password: String) {
        accounts.deleteAccount(password)
        // The account is gone, so its screens are too: finish here even if they were closed.
        withContext(NonCancellable) {
            repository.deleteAll(member.uid)
            cloudPhotos.clear()
        }
    }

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

/** A factory for a view model that needs something from the [AppContainer]. */
inline fun <reified VM : ViewModel> containerViewModel(crossinline create: (AppContainer) -> VM): ViewModelProvider.Factory =
    viewModelFactory { initializer { create((this[APPLICATION_KEY] as FieldVisitsApp).container) } }
