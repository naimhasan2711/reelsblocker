package com.nakibul.hassan.reelsblocker.core.model

import java.time.Duration

/** How blocking behaves once protection is active (F17). Sealed so new modes can be added safely. */
sealed interface BlockMode {
    /** (A) Every Short is blocked. */
    data object BlockAllShorts : BlockMode

    /** (B) Allow [limit] Shorts per period, then run [onLimit] (F18–F20, ADR-014). */
    data class ShortsLimit(
        val limit: Int = DEFAULT_LIMIT,
        /** A Short counts once it has been on screen this long; [Duration.ZERO] counts every Short shown. */
        val minWatch: Duration = DEFAULT_MIN_WATCH,
        val onLimit: LimitAction = LimitAction.LockAllYouTube,
        val lockDuration: LockDuration = LockDuration.UntilDailyReset,
        val trigger: LimitTrigger = LimitTrigger.OnNextShort,
        /** Show a warning when this many Shorts are left (F20). */
        val warnAtRemaining: Set<Int> = DEFAULT_WARNINGS
    ) : BlockMode {
        init {
            require(limit in LIMIT_RANGE) { "limit must be in $LIMIT_RANGE" }
            require(!minWatch.isNegative) { "minWatch must not be negative" }
            // Thresholds ≥ limit are allowed (they simply never fire), so defaults work for small limits.
            require(warnAtRemaining.all { it >= 1 }) { "warnings must be at least 1" }
        }

        companion object {
            const val DEFAULT_LIMIT = 10
            val LIMIT_RANGE = 1..100
            val DEFAULT_MIN_WATCH: Duration = Duration.ofSeconds(2)
            val DEFAULT_WARNINGS = setOf(3, 1)
        }
    }

    /** (C) Allow [allowance] of Shorts watch time per period, then run [onLimit] (F9). */
    data class TimeAllowance(
        val allowance: Duration = DEFAULT_ALLOWANCE,
        val onLimit: LimitAction = LimitAction.BlockShortsOnly,
        val warnAtRemaining: Duration = DEFAULT_WARNING
    ) : BlockMode {
        init {
            require(!allowance.isNegative && !allowance.isZero) { "allowance must be positive" }
        }

        companion object {
            val DEFAULT_ALLOWANCE: Duration = Duration.ofMinutes(15)
            val DEFAULT_WARNING: Duration = Duration.ofMinutes(2)
        }
    }
}

/** What happens when a limit is reached (F19). */
enum class LimitAction {
    /** Lock the YouTube app and YouTube in browsers. */
    LockAllYouTube,

    /** Keep the rest of YouTube usable, block only Shorts. */
    BlockShortsOnly
}

/** How long a limit lock lasts (F19). The counter resets when the lock ends. */
sealed interface LockDuration {
    data object UntilDailyReset : LockDuration

    data class Cooldown(val duration: Duration) : LockDuration {
        init {
            require(!duration.isNegative && !duration.isZero) { "cooldown must be positive" }
        }
    }
}

/** When the lock engages (ADR-014). */
enum class LimitTrigger {
    /** The user may watch exactly N Shorts; the (N+1)th unseen Short triggers the lock. */
    OnNextShort,

    /** Lock immediately after the Nth Short is counted. */
    AtLimit
}
