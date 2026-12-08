package com.nakibul.hassan.reelsblocker.core.model

import java.time.Duration
import java.time.LocalDate

/**
 * Numbers for one counting period (labelled by the period's start date). Only counts and
 * durations — never titles, ids or URLs (brief §4.3).
 */
data class DailyStats(
    val date: LocalDate,
    val shortsWatched: Int = 0,
    val watchTime: Duration = Duration.ZERO,
    val shortsBlocked: Int = 0,
    val locks: Int = 0,
    /** The Instagram part of [shortsWatched], [watchTime] and [shortsBlocked] (ADR-051); the rest is YouTube. */
    val instagram: PlatformShare = PlatformShare(),
    /** The Facebook part (ADR-058). */
    val facebook: PlatformShare = PlatformShare(),
    /** The TikTok part (ADR-059). */
    val tiktok: PlatformShare = PlatformShare()
)

/** One platform's share of a period's totals. Numbers only. */
data class PlatformShare(val watched: Int = 0, val watchTime: Duration = Duration.ZERO, val blocked: Int = 0) {
    operator fun plus(other: PlatformShare) =
        PlatformShare(watched + other.watched, watchTime + other.watchTime, blocked + other.blocked)
}

/** An increment to the current period's [DailyStats]. */
data class StatsDelta(
    val shortsWatched: Int = 0,
    val watchTime: Duration = Duration.ZERO,
    val shortsBlocked: Int = 0,
    val locks: Int = 0,
    /** The Instagram part of this increment. */
    val instagram: PlatformShare = PlatformShare(),
    /** The Facebook part of this increment. */
    val facebook: PlatformShare = PlatformShare(),
    /** The TikTok part of this increment. */
    val tiktok: PlatformShare = PlatformShare()
)

/** Aggregated view for the Stats screen. [days] is oldest first and has no gaps. */
data class StatsSummary(
    val days: List<DailyStats>,
    val totalWatched: Int,
    val totalWatchTime: Duration,
    val totalBlocked: Int,
    val totalLocks: Int,
    /** Consecutive days up to today that stayed within the current goal (see ObserveStatsUseCase). */
    val streakDays: Int,
    /** The Instagram part of the totals; YouTube is the rest. */
    val instagram: PlatformShare = PlatformShare(),
    /** The Facebook part of the totals. */
    val facebook: PlatformShare = PlatformShare(),
    /** The TikTok part of the totals. */
    val tiktok: PlatformShare = PlatformShare()
)

/** Wrong-PIN bookkeeping, kept next to the PIN hash and never backed up. */
data class PinAttempts(val failed: Int = 0, val lockedUntil: TrustedDeadline? = null)

/** What a PIN prompt shows (shared by every screen that guards a change). */
data class PinPromptState(val visible: Boolean = false, val error: PinPromptError? = null)

sealed interface PinPromptError {
    data class Wrong(val attemptsBeforeLockout: Int) : PinPromptError

    data class LockedOut(val remaining: java.time.Duration) : PinPromptError
}
