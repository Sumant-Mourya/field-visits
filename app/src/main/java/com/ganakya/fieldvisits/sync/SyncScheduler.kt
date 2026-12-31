package com.ganakya.fieldvisits.sync

import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import java.util.concurrent.TimeUnit

/**
 * Queues the sync as one unique WorkManager job. WorkManager is what makes the retry dependable:
 * - it waits for a network before it runs (the CONNECTED constraint),
 * - it retries a failed run with exponential back-off (10 s, 20 s, 40 s ... up to 5 h),
 * - and it keeps the queued job when the app is closed or the phone restarts.
 */
class SyncScheduler(private val workManager: WorkManager) {

    /** At app start: queue a sync unless one is already queued or running. */
    fun ensureScheduled() = enqueue(ExistingWorkPolicy.KEEP)

    /**
     * After a new visit, or when the agent asks: sync now. This replaces a queued job, so a long
     * back-off wait is skipped. A replaced running job puts its visit back to PENDING (SyncEngine).
     */
    fun syncNow() = enqueue(ExistingWorkPolicy.REPLACE)

    val isSyncing: Flow<Boolean> = workManager.getWorkInfosForUniqueWorkFlow(WORK_NAME)
        .map { infos -> infos.any { it.state == WorkInfo.State.RUNNING } }
        .distinctUntilChanged()

    private fun enqueue(policy: ExistingWorkPolicy) {
        val request = OneTimeWorkRequestBuilder<SyncWorker>()
            .setConstraints(
                Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build(),
            )
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 10, TimeUnit.SECONDS)
            .build()
        workManager.enqueueUniqueWork(WORK_NAME, policy, request)
    }

    private companion object {
        const val WORK_NAME = "sync-visits"
    }
}
