package com.ganakya.fieldvisits.ui.common

import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.ganakya.fieldvisits.cloud.userMessage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** Something a button does that takes a while and may fail: one at a time, with a message if it does. */
class UserAction(private val scope: CoroutineScope) {
    var isRunning by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)
        private set

    fun run(onDone: () -> Unit = {}, block: suspend () -> Unit) {
        if (isRunning) return
        isRunning = true
        error = null
        scope.launch {
            try {
                block()
                onDone()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("UserAction", "Failed", e)
                error = e.userMessage()
            } finally {
                isRunning = false
            }
        }
    }

    fun clearError() {
        error = null
    }
}
