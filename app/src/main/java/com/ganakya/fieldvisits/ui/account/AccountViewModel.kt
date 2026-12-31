package com.ganakya.fieldvisits.ui.account

import android.util.Patterns
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ganakya.fieldvisits.account.AccountRepository
import com.ganakya.fieldvisits.cloud.UserMessageException
import com.ganakya.fieldvisits.containerViewModel
import com.ganakya.fieldvisits.ui.common.UserAction

/** Signing in, and for an owner, signing up and starting a company. */
class AccountViewModel(private val accounts: AccountRepository) : ViewModel() {

    val action = UserAction(viewModelScope)

    /** Where a password reset was sent, once it has been. */
    var resetSentTo by mutableStateOf<String?>(null)
        private set

    fun signIn(email: String, password: String) = action.run {
        checkEmail(email)
        if (password.isEmpty()) throw UserMessageException("Enter your password")
        accounts.signIn(email, password)
    }

    fun signUp(email: String, password: String) = action.run {
        checkEmail(email)
        checkNewPassword(password)
        accounts.signUp(email, password)
    }

    fun resetPassword(email: String) = action.run {
        checkEmail(email)
        accounts.sendPasswordReset(email)
        resetSentTo = email.trim()
    }

    fun startCompany(name: String, companyName: String) = action.run {
        checkName(name)
        if (companyName.trim().length < 2) throw UserMessageException("Enter your company's name")
        accounts.startCompany(name, companyName)
    }

    fun deleteAccount(password: String) = action.run {
        if (password.isEmpty()) throw UserMessageException("Enter your password")
        accounts.deleteAccount(password)
    }

    fun signOut() = accounts.signOut()

    companion object {
        const val MIN_PASSWORD = 8
        const val MAX_NAME = 60
        val Factory = containerViewModel { AccountViewModel(it.accounts) }
    }
}

// What a person has to type for an account, their own or an agent's.

internal fun checkEmail(email: String) {
    if (!Patterns.EMAIL_ADDRESS.matcher(email.trim()).matches()) throw UserMessageException("Enter a valid email address")
}

internal fun checkNewPassword(password: String) {
    if (password.length < AccountViewModel.MIN_PASSWORD) {
        throw UserMessageException("Use at least ${AccountViewModel.MIN_PASSWORD} characters for the password")
    }
}

internal fun checkName(name: String, message: String = "Enter your name") {
    if (name.trim().length < 2) throw UserMessageException(message)
}
