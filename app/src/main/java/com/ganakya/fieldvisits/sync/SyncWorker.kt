package com.ganakya.fieldvisits.sync

import android.content.Context
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.ganakya.fieldvisits.FieldVisitsApp
import com.ganakya.fieldvisits.account.Session
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull

/** One sync run. If anything is still unsent, it asks WorkManager to run it again after a back-off. */
class SyncWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val container = (applicationContext as FieldVisitsApp).container
        // The job may be what started the app, before it's known who is signed in.
        val session = withTimeoutOrNull(SESSION_WAIT_MS) {
            container.accounts.session.first { it != Session.Loading }
        } ?: return Result.retry()
        // Signed out or removed: the visits wait on the phone. Signing in queues this job again.
        if (session !is Session.SignedIn) return Result.success()

        val result = container.syncEngine.syncPending()
        Log.i(TAG, "Run ${runAttemptCount + 1}: $result")
        return if (result.needsRetry) Result.retry() else Result.success()
    }

    private companion object {
        const val TAG = "SyncWorker"
        const val SESSION_WAIT_MS = 20_000L
    }
}
