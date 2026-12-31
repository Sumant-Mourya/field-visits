package com.ganakya.fieldvisits.ui.visits

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.launch
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.ganakya.fieldvisits.FieldVisitsApp
import com.ganakya.fieldvisits.data.SyncStatus
import com.ganakya.fieldvisits.data.Visit
import com.ganakya.fieldvisits.data.VisitRepository
import com.ganakya.fieldvisits.sync.ConnectivityObserver
import com.ganakya.fieldvisits.sync.SyncScheduler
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
    val isOffline: Boolean = false,
    val isSyncing: Boolean = false,
) {
    val syncedCount: Int get() = visits.count { it.syncStatus == SyncStatus.SYNCED }
    val rejectedCount: Int get() = visits.count { it.syncStatus == SyncStatus.REJECTED }
    val waitingCount: Int get() = visits.size - syncedCount - rejectedCount
}

class VisitsViewModel(
    private val repository: VisitRepository,
    connectivity: ConnectivityObserver,
    private val scheduler: SyncScheduler,
) : ViewModel() {

    val uiState: StateFlow<VisitsUiState> = combine(
        repository.observeToday(),
        repository.observeEarlierNotSynced(),
        connectivity.isOnline,
        scheduler.isSyncing,
    ) { visits, earlier, online, syncing ->
        VisitsUiState(
            visits = visits,
            earlierNotSynced = earlier,
            // Both lists emit again at midnight, so the date in the title moves on with them.
            today = LocalDate.now(),
            loading = false,
            isOffline = !online,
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
                    scheduler = container.syncScheduler,
                )
            }
        }
    }
}
