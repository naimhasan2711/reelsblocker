package com.nakibul.hassan.reelsblocker.core.domain.usecase

import com.nakibul.hassan.reelsblocker.core.common.time.TimeSource
import com.nakibul.hassan.reelsblocker.core.domain.repository.PolicyRepository
import com.nakibul.hassan.reelsblocker.core.domain.repository.StatsRepository
import com.nakibul.hassan.reelsblocker.core.domain.time.Periods
import com.nakibul.hassan.reelsblocker.core.model.BlockMode
import com.nakibul.hassan.reelsblocker.core.model.BlockingPolicy
import com.nakibul.hassan.reelsblocker.core.model.DailyStats
import com.nakibul.hassan.reelsblocker.core.model.PlatformShare
import com.nakibul.hassan.reelsblocker.core.model.ShortsPlatform
import com.nakibul.hassan.reelsblocker.core.model.StatsDelta
import com.nakibul.hassan.reelsblocker.core.model.StatsSummary
import java.time.Duration
import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map

/** Adds to the current period's stats and keeps at most [RETENTION_DAYS] of history. */
class RecordStatsUseCase
@Inject
constructor(
    private val stats: StatsRepository,
    private val policies: PolicyRepository,
    private val time: TimeSource
) {
    @Volatile private var prunedFor: LocalDate? = null

    suspend operator fun invoke(delta: StatsDelta) {
        if (delta == StatsDelta()) return
        val today = Periods.periodOf(time.now(), time.zone(), policies.policy.first().dailyResetTime)
        stats.add(today, delta)
        if (prunedFor != today) {
            // Moving the clock a year ahead used to delete all history at once. Each pruning now
            // drops at most MAX_PRUNE_DAYS of the oldest days, so a temporary jump costs little and a
            // real long gap still catches up over a few days (ADR-064).
            val cutoff = today.minusDays(RETENTION_DAYS)
            val oldest = stats.oldestDate()
            if (oldest != null && oldest < cutoff) {
                stats.deleteBefore(minOf(cutoff, oldest.plusDays(MAX_PRUNE_DAYS)))
            }
            prunedFor = today
        }
    }

    companion object {
        const val RETENTION_DAYS = 90L
        const val MAX_PRUNE_DAYS = 7L
    }
}

/** Last [days] periods with totals and a streak, gap-free for charts (F12). */
class ObserveStatsUseCase
@Inject
constructor(
    private val stats: StatsRepository,
    private val policies: PolicyRepository,
    private val time: TimeSource
) {
    @OptIn(ExperimentalCoroutinesApi::class)
    operator fun invoke(days: Int): Flow<StatsSummary> {
        require(days > 0) { "days must be positive" }
        return policies.policy.flatMapLatest { policy ->
            val today = Periods.periodOf(time.now(), time.zone(), policy.dailyResetTime)
            val from = today.minusDays(days - 1L)
            stats.observe(from).map { stored -> summarize(stored, from, today, policy) }
        }
    }

    private fun summarize(
        stored: List<DailyStats>,
        from: LocalDate,
        today: LocalDate,
        policy: BlockingPolicy
    ): StatsSummary {
        val byDate = stored.associateBy { it.date }
        val days = generateSequence(from) { it.plusDays(1) }.takeWhile { !it.isAfter(today) }.map {
            byDate[it]
                ?: DailyStats(it)
        }.toList()
        val firstTracked = stored.minOfOrNull { it.date }
        return StatsSummary(
            days = days,
            totalWatched = days.sumOf { it.shortsWatched },
            totalWatchTime = days.fold(Duration.ZERO) { sum, day -> sum + day.watchTime },
            totalBlocked = days.sumOf { it.shortsBlocked },
            totalLocks = days.sumOf { it.locks },
            instagram = days.fold(PlatformShare()) { sum, day -> sum + day.instagram },
            facebook = days.fold(PlatformShare()) { sum, day -> sum + day.facebook },
            tiktok = days.fold(PlatformShare()) { sum, day -> sum + day.tiktok },
            streakDays =
                if (firstTracked == null) {
                    0
                } else {
                    days.reversed().takeWhile { !it.date.isBefore(firstTracked) && onTrack(it, policy) }.size
                }
        )
    }

    /**
     * A day is on track when no limit lock was hit and each app's usage stayed within its current goal
     * (ADR-053). The goal is today's setting, applied to past days too, so the streak reflects what the
     * user aims for now.
     */
    private fun onTrack(
        day: DailyStats,
        policy: BlockingPolicy
    ): Boolean {
        val instagram = day.instagram
        val facebook = day.facebook
        val tiktok = day.tiktok
        val youtube =
            PlatformShare(
                day.shortsWatched - instagram.watched - facebook.watched - tiktok.watched,
                day.watchTime - instagram.watchTime - facebook.watchTime - tiktok.watchTime
            )
        return day.locks == 0 &&
            withinGoal(youtube, policy.modeFor(ShortsPlatform.YouTube)) &&
            withinGoal(instagram, policy.modeFor(ShortsPlatform.Instagram)) &&
            withinGoal(facebook, policy.modeFor(ShortsPlatform.Facebook)) &&
            withinGoal(tiktok, policy.modeFor(ShortsPlatform.TikTok))
    }

    private fun withinGoal(
        usage: PlatformShare,
        mode: BlockMode
    ): Boolean =
        when (mode) {
            BlockMode.BlockAllShorts -> usage.watched == 0
            is BlockMode.ShortsLimit -> usage.watched <= mode.limit
            is BlockMode.TimeAllowance -> usage.watchTime <= mode.allowance
        }
}
