package com.fieldvisits.app.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.fieldvisits.app.FieldVisitsApp
import com.fieldvisits.app.sync.FakeServerSettings
import com.fieldvisits.app.sync.FakeServerSettingsStore
import com.fieldvisits.app.sync.FakeVisitApi
import com.fieldvisits.app.sync.SyncScheduler
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn

class SettingsViewModel(
    private val serverSettingsStore: FakeServerSettingsStore,
    private val scheduler: SyncScheduler,
    private val fakeApi: FakeVisitApi,
) : ViewModel() {

    val serverSettings: StateFlow<FakeServerSettings> = serverSettingsStore.settings
    val serverReceived: StateFlow<Int> = fakeApi.receivedCount
    val serverRejectsNext: StateFlow<Boolean> = fakeApi.rejectNext
    val isSyncing: StateFlow<Boolean> =
        scheduler.isSyncing.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    fun syncNow() = scheduler.syncNow()

    fun setRejectNext(reject: Boolean) = fakeApi.rejectNextUpload(reject)

    fun setSimulatedOffline(offline: Boolean) {
        serverSettingsStore.update { it.copy(offline = offline) }
        // Coming back "online" should not wait out a back-off timer.
        if (!offline) scheduler.syncNow()
    }

    fun setFailureRate(rate: Float) = serverSettingsStore.update { it.copy(failureRate = rate) }

    companion object {
        val Factory = viewModelFactory {
            initializer {
                val container = (this[APPLICATION_KEY] as FieldVisitsApp).container
                SettingsViewModel(
                    serverSettingsStore = container.serverSettings,
                    scheduler = container.syncScheduler,
                    fakeApi = container.fakeApi,
                )
            }
        }
    }
}
