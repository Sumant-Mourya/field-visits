package com.fieldvisits.app.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.fieldvisits.app.AppContainer
import com.fieldvisits.app.account.Member
import com.fieldvisits.app.account.Role
import com.fieldvisits.app.cloud.UserMessageException
import com.fieldvisits.app.containerViewModel
import com.fieldvisits.app.ui.common.UserAction
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class SettingsViewModel(private val member: Member, private val container: AppContainer) : ViewModel() {

    val deleting = UserAction(viewModelScope)

    val companyName: StateFlow<String?> = container.team.company(member.companyId).map { it?.name }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val isSyncing: StateFlow<Boolean> =
        container.syncScheduler.isSyncing.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    fun syncNow() = container.syncScheduler.syncNow()

    suspend fun countNotSent(): Int = container.repository.countNotSynced()

    fun signOut() {
        viewModelScope.launch {
            container.cloudPhotos.clear()
            container.accounts.signOut()
        }
    }

    fun deleteAccount(password: String) = deleting.run {
        if (password.isEmpty()) throw UserMessageException("Enter your password")
        container.deleteAccount(member, password)
    }

    companion object {
        fun factory(member: Member) = containerViewModel { SettingsViewModel(member, it) }
    }
}

val Role.label: String
    get() = when (this) {
        Role.OWNER -> "Owner"
        Role.AGENT -> "Field agent"
    }
