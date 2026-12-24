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
import com.fieldvisits.app.sync.FakeServerSettingsStore
import com.fieldvisits.app.sync.SyncScheduler
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import java.time.LocalDate

data class VisitsUiState(
    val visits: List<Visit> = emptyList(),
    /** Visits from earlier days still waiting to sync (or refused), so they aren't out of sight. */
    val earlierNotSynced: List<Visit> = emptyList(),
    val today: LocalDate = LocalDate.now(),
    val loading: Boolean = true,
    /** No network, or "no signal" switched on in Settings > Test the sync. */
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
    serverSettingsStore: FakeServerSettingsStore,
    private val scheduler: SyncScheduler,
) : ViewModel() {

    val uiState: StateFlow<VisitsUiState> = combine(
        repository.observeToday(),
        repository.observeEarlierNotSynced(),
        connectivity.isOnline,
        serverSettingsStore.settings,
        scheduler.isSyncing,
    ) { visits, earlier, online, settings, syncing ->
        VisitsUiState(
            visits = visits,
            earlierNotSynced = earlier,
            // Both lists emit again at midnight, so the date in the title moves on with them.
            today = LocalDate.now(),
            loading = false,
            isOffline = !online || settings.offline,
            offlineIsSimulated = online && settings.offline,
            isSyncing = syncing,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), VisitsUiState())

    fun syncNow() = scheduler.syncNow()

    fun resend(visitId: String) {
        viewModelScope.launch { repository.resend(visitId) }
    }

    companion object {
        val Factory = viewModelFactory {
            initializer {
                val container = (this[APPLICATION_KEY] as FieldVisitsApp).container
                VisitsViewModel(
                    repository = container.repository,
                    connectivity = container.connectivity,
                    serverSettingsStore = container.serverSettings,
                    scheduler = container.syncScheduler,
                )
            }
        }
    }
}
