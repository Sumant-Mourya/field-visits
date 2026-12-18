package com.fieldvisits.app.sync

import android.content.Context
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.fieldvisits.app.FieldVisitsApp

/** One sync run. If anything is still unsent, it asks WorkManager to run it again after a back-off. */
class SyncWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val engine = (applicationContext as FieldVisitsApp).container.syncEngine
        val result = engine.syncPending()
        Log.i(TAG, "Run ${runAttemptCount + 1}: $result")
        return if (result.needsRetry) Result.retry() else Result.success()
    }

    private companion object {
        const val TAG = "SyncWorker"
    }
}
