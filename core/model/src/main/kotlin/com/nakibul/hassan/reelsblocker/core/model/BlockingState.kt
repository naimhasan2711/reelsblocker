package com.nakibul.hassan.reelsblocker.core.model

import java.time.Duration

/**
 * The single answer to "should we block right now?" (brief §3.2). Produced only by
 * `BlockingStateCalculator`; UI, service, tile and widget all observe the same value.
 */
sealed interface BlockingState {
    /** Master switch off: the service does nothing beyond reading this cached value. */
    data object Off : BlockingState

    /** Switched on, waiting for the activation delay. */
    data class Pending(val remaining: Duration) : BlockingState

    /** Switched on, but outside every configured schedule window. */
    data object OutsideSchedule : BlockingState

    /** Blocking is live. */
    sealed interface Active : BlockingState {
        /** Mode A: every Short is blocked. */
        data object AllShorts : Active

        /** Mode B, before the lock engages. */
        data class Counting(
            val count: Int,
            val limit: Int,
            val minWatch: Duration,
            val onLimit: LimitAction,
            /** True when the next unseen Short must trigger the lock (count ≥ limit, OnNextShort). */
            val lockOnNextShort: Boolean,
            /** True when the next counted Short reaches the limit and must lock at once (AtLimit). */
            val lockOnNextCount: Boolean,
            /** True when the remaining count is at or below the highest warning threshold. */
            val warning: Boolean
        ) : Active {
            val remaining: Int get() = (limit - count).coerceAtLeast(0)
        }

        /** Mode C, before the allowance runs out. */
        data class Allowance(val remaining: Duration, val total: Duration, val warning: Boolean) : Active
    }

    /** A limit was reached; [action] applies until the lock ends. */
    data class LockedOut(val remaining: Duration, val action: LimitAction) : BlockingState
}

/**
 * Each app's state (ADR-053). The master switch, activation delay and schedules are shared, so
 * Off, Pending and OutsideSchedule are always the same for both; modes, counts and locks differ.
 */
data class BlockingStates(
    val youtube: BlockingState = BlockingState.Off,
    val instagram: BlockingState = BlockingState.Off,
    val facebook: BlockingState = BlockingState.Off,
    val tiktok: BlockingState = BlockingState.Off
) {
    fun of(platform: ShortsPlatform): BlockingState =
        when (platform) {
            ShortsPlatform.YouTube -> youtube
            ShortsPlatform.Instagram -> instagram
            ShortsPlatform.Facebook -> facebook
            ShortsPlatform.TikTok -> tiktok
        }

    /**
     * Nothing can be blocked anywhere: every app is switched off, waiting for the delay, or outside its
     * schedule. One app being idle is not enough: a per-app lock outlives the schedule, so Instagram
     * can still be locked while YouTube is outside its schedule.
     */
    val isIdle: Boolean
        get() = youtube.idle && instagram.idle && facebook.idle && tiktok.idle

    private val BlockingState.idle: Boolean
        get() = this == BlockingState.Off || this == BlockingState.OutsideSchedule || this is BlockingState.Pending
}
