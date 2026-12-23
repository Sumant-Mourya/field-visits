package com.fieldvisits.app.ui.visits

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.launch
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.fieldvisits.app.FieldVisitsApp
import com.fieldvisits.app.data.SyncStatus
import com.fieldvisits.app.data.Visit
import com.fieldvisits.app.data.VisitRepository
import com.fieldvisits.app.sync.ConnectivityObserver
import com.fieldvisits.app.sync.FakeServerSettings
import com.fieldvisits.app.sync.FakeServerSettingsStore
import com.fieldvisits.app.sync.FakeVisitApi
import com.fieldvisits.app.sync.SyncScheduler
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

data class VisitsUiState(
    val visits: List<Visit> = emptyList(),
    val loading: Boolean = true,
    /** No network, or "no signal" switched on in the test panel. */
    val isOffline: Boolean = false,
    val offlineIsSimulated: Boolean = false,
    val isSyncing: Boolean = false,
) {
    val syncedCount: Int get() = visits.count { it.syncStatus == SyncStatus.SYNCED }
    val rejectedCount: Int get() = visits.count { it.syncStatus == SyncStatus.REJECTED }
    val waitingCount: Int get() = visits.size - syncedCount - rejectedCount
}

class VisitsViewModel(
    private val repository: VisitRepository,
    connectivity: ConnectivityObserver,
    private val serverSettingsStore: FakeServerSettingsStore,
    private val scheduler: SyncScheduler,
    private val fakeApi: FakeVisitApi,
) : ViewModel() {

    val serverReceived: StateFlow<Int> = fakeApi.receivedCount
    val serverRejectsNext: StateFlow<Boolean> = fakeApi.rejectNext

    val uiState: StateFlow<VisitsUiState> = combine(
        repository.observeToday(),
        connectivity.isOnline,
        serverSettingsStore.settings,
        scheduler.isSyncing,
    ) { visits, online, settings, syncing ->
        VisitsUiState(
            visits = visits,
            loading = false,
            isOffline = !online || settings.offline,
            offlineIsSimulated = online && settings.offline,
            isSyncing = syncing,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), VisitsUiState())

    val serverSettings: StateFlow<FakeServerSettings> = serverSettingsStore.settings

    fun syncNow() = scheduler.syncNow()

    fun resend(visitId: String) {
        viewModelScope.launch { repository.resend(visitId) }
    }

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
                VisitsViewModel(
                    repository = container.repository,
                    connectivity = container.connectivity,
                    serverSettingsStore = container.serverSettings,
                    scheduler = container.syncScheduler,
                    fakeApi = container.fakeApi,
                )
            }
        }
    }
}
