package com.nakibul.hassan.reelsblocker.blocker.service.alert

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import java.util.concurrent.TimeUnit

/**
 * Every 15 minutes (WorkManager's minimum), re-checks that protection is really working and alerts
 * if it is not (F22). Covers the cases the service can't report itself: an OEM killing the process,
 * or the system unbinding the service without a callback.
 */
@HiltWorker
class ProtectionWatchdogWorker
@AssistedInject
constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val check: CheckProtectionAlert
) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        check()
        return Result.success()
    }

    companion object {
        const val UNIQUE_NAME = "protection-watchdog"

        /** Idempotent: keeps an existing schedule. Called on every app start. */
        fun schedule(workManager: WorkManager) {
            val request = PeriodicWorkRequestBuilder<ProtectionWatchdogWorker>(
                INTERVAL_MINUTES,
                TimeUnit.MINUTES
            ).build()
            workManager.enqueueUniquePeriodicWork(UNIQUE_NAME, ExistingPeriodicWorkPolicy.KEEP, request)
        }

        private const val INTERVAL_MINUTES = 15L
    }
}
