package com.dcal.workers

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.Constraints
import androidx.work.NetworkType
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.dcal.data.sync.FullSyncResult
import com.dcal.data.sync.SyncCoordinator
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import timber.log.Timber
import java.util.concurrent.TimeUnit

/**
 * WorkManager worker that runs the full two-way sync.
 *
 * Scheduled in two modes:
 * - **Periodic** (every N minutes, default 30): background sync
 * - **Expedited one-shot**: triggered on app open or after local edits
 */
@HiltWorker
class SyncWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val syncCoordinator: SyncCoordinator,
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        Timber.i("SyncWorker started")
        val result: FullSyncResult = try {
            syncCoordinator.syncAll()
        } catch (e: Exception) {
            Timber.e(e, "SyncWorker failed unexpectedly")
            return Result.retry()
        }

        Timber.i(
            "SyncWorker done: pulled=${result.totalPulled} pushed=${result.totalPushed} " +
                "deleted=${result.totalDeleted} errors=${result.totalErrors}",
        )

        // Log each error at ERROR level so it's visible in logcat
        result.results.forEach { syncResult ->
            Timber.e("Sync result [${syncResult.calendarName}]: pulled=${syncResult.pulled} pushed=${syncResult.pushed} ok=${syncResult.ok}")
            syncResult.errors.forEach { err ->
                Timber.e("Sync error [${syncResult.calendarName}]: $err")
            }
        }

        // If there were errors, retry with backoff
        return if (result.hasErrors && runCount < MAX_RETRIES) {
            Result.retry()
        } else {
            Result.success()
        }
    }

    private val runCount: Int
        get() = runAttemptCount

    companion object {
        const val PERIODIC_WORK_NAME = "dcal-sync-periodic"
        const val ONESHOT_WORK_NAME = "dcal-sync-now"
        private const val MAX_RETRIES = 3
        private const val DEFAULT_INTERVAL_MINUTES = 30L

        /**
         * Schedule (or replace) the periodic background sync.
         * Default: every 30 minutes, requires network.
         */
        fun schedulePeriodic(
            context: Context,
            intervalMinutes: Long = DEFAULT_INTERVAL_MINUTES,
        ) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()

            val request = PeriodicWorkRequestBuilder<SyncWorker>(
                intervalMinutes.coerceIn(15, 1440),
                TimeUnit.MINUTES,
            )
                .setConstraints(constraints)
                .build()

            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                PERIODIC_WORK_NAME,
                ExistingPeriodicWorkPolicy.UPDATE,
                request,
            )
        }

        /**
         * Trigger an immediate expedited sync (e.g. on app open or after an edit).
         * Falls back to a normal one-shot if the expedited quota is exhausted.
         */
        fun syncNow(context: Context) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()

            val request = OneTimeWorkRequestBuilder<SyncWorker>()
                .setConstraints(constraints)
                .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
                .build()

            WorkManager.getInstance(context).enqueueUniqueWork(
                ONESHOT_WORK_NAME,
                ExistingWorkPolicy.KEEP,
                request,
            )
        }

        /**
         * Cancel all pending sync work.
         */
        fun cancelAll(context: Context) {
            WorkManager.getInstance(context).also {
                it.cancelUniqueWork(PERIODIC_WORK_NAME)
                it.cancelUniqueWork(ONESHOT_WORK_NAME)
            }
        }
    }
}
