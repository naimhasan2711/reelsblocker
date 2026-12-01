package com.nakibul.hassan.reelsblocker.core.model

import java.time.Duration
import java.time.LocalDate

/**
 * Per-period usage counter (F18). Persisted immediately on every change so process death or a
 * reboot never resets it (brief §5.5.9). Holds only numbers — never titles, IDs or URLs.
 */
data class UsageCounter(
    /** Local date of the counting period (a period starts at the daily reset time). */
    val period: LocalDate,
    /**
     * Trusted end of the period, so moving the clock forward can't reset the count early
     * (ADR-012b). Null until the first normalization.
     */
    val periodEnds: TrustedDeadline? = null,
    val shortsCount: Int = 0,
    val watchTime: Duration = Duration.ZERO,
    /** Active limit lock, if any. */
    val lock: TrustedDeadline? = null,
    val emergencyUnlocks: Int = 0
)

/** Usage facts reported by the blocker engine to the domain layer. */
sealed interface UsageEvent {
    /** A Short satisfied the "counts as watched" rule. */
    data object ShortViewed : UsageEvent

    /** A Short the user hasn't watched yet appeared while the limit is already used up. */
    data object UnseenShortAtLimit : UsageEvent

    /** Time spent on Shorts screens (allowance mode). */
    data class WatchTime(val duration: Duration) : UsageEvent
}

/** Side effects the UI/notifications react to (F20, F22). */
sealed interface UsageEffect {
    data class Warning(val remainingShorts: Int?, val remainingTime: Duration?) : UsageEffect

    data class LimitReached(val action: LimitAction, val lockRemaining: Duration) : UsageEffect
}
