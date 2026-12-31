package com.ganakya.fieldvisits.cloud

import com.google.firebase.FirebaseNetworkException
import com.google.firebase.FirebaseTooManyRequestsException
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.google.firebase.auth.FirebaseAuthRecentLoginRequiredException
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.FirebaseAuthWeakPasswordException
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.FirebaseFirestoreException.Code

/** A problem worded for the person using the app. */
class UserMessageException(message: String) : Exception(message)

/** What to tell the person when a call to Firebase fails. */
fun Throwable.userMessage(): String = when (this) {
    is UserMessageException -> message!!
    is FirebaseNetworkException, is NoConnectionException -> NO_CONNECTION
    is FirebaseTooManyRequestsException -> "Too many tries. Wait a few minutes, then try again."
    is FirebaseAuthWeakPasswordException -> "Choose a stronger password"
    is FirebaseAuthUserCollisionException -> "There's already an account with this email. Sign in instead."
    is FirebaseAuthInvalidUserException, is FirebaseAuthInvalidCredentialsException -> "The email or password isn't right"
    is FirebaseAuthRecentLoginRequiredException -> "Sign in again first, then try once more"
    is FirebaseFirestoreException -> when (code) {
        Code.UNAVAILABLE, Code.DEADLINE_EXCEEDED -> NO_CONNECTION
        Code.PERMISSION_DENIED, Code.UNAUTHENTICATED -> "Your account isn't allowed to do this"
        Code.RESOURCE_EXHAUSTED -> "The server has reached today's limit. Try again tomorrow."
        else -> SOMETHING_WRONG
    }
    else -> SOMETHING_WRONG
}

private const val NO_CONNECTION = "No connection. Check your signal, then try again."
private const val SOMETHING_WRONG = "Something went wrong. Try again."
