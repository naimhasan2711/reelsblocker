package com.nakibul.hassan.reelsblocker.work

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.nakibul.hassan.reelsblocker.core.domain.repository.RulesUpdateRepository
import com.nakibul.hassan.reelsblocker.core.model.RulesCheckResult
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import java.util.concurrent.TimeUnit

/**
 * Once a day, while online, downloads and applies newer signed detection rules (ADR-049). A failed
 * check is retried with backoff; the active rules never change unless a newer valid set arrives.
 */
@HiltWorker
class RulesUpdateWorker
@AssistedInject
constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val rules: RulesUpdateRepository
) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result =
        when (rules.checkForUpdate()) {
            RulesCheckResult.FAILED -> if (runAttemptCount < MAX_RETRIES) Result.retry() else Result.success()
            RulesCheckResult.UPDATED, RulesCheckResult.UP_TO_DATE -> Result.success()
        }

    companion object {
        const val UNIQUE_NAME = "rules-update"

        /** Idempotent: keeps an existing schedule. Called on every app start. */
        fun schedule(workManager: WorkManager) {
            val request =
                PeriodicWorkRequestBuilder<RulesUpdateWorker>(INTERVAL_HOURS, TimeUnit.HOURS)
                    .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                    .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, BACKOFF_MINUTES, TimeUnit.MINUTES)
                    .build()
            workManager.enqueueUniquePeriodicWork(UNIQUE_NAME, ExistingPeriodicWorkPolicy.KEEP, request)
        }

        private const val INTERVAL_HOURS = 24L
        private const val BACKOFF_MINUTES = 30L
        private const val MAX_RETRIES = 3
    }
}
