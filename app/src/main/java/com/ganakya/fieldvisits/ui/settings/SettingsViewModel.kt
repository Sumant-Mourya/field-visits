package com.ganakya.fieldvisits.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ganakya.fieldvisits.AppContainer
import com.ganakya.fieldvisits.account.Member
import com.ganakya.fieldvisits.account.Role
import com.ganakya.fieldvisits.cloud.UserMessageException
import com.ganakya.fieldvisits.containerViewModel
import com.ganakya.fieldvisits.ui.common.UserAction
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
