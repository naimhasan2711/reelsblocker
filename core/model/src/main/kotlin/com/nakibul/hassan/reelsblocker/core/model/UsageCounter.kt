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
    val emergencyUnlocks: Int = 0,
    /**
     * Instagram's own count, time and lock (ADR-053). The fields above are YouTube's; the period and
     * the emergency-unlock budget are shared.
     */
    val instagram: PlatformUsage = PlatformUsage(),
    /** Facebook's own count, time and lock (ADR-058). */
    val facebook: PlatformUsage = PlatformUsage(),
    /** TikTok's own count, time and lock (ADR-059). */
    val tiktok: PlatformUsage = PlatformUsage()
) {
    /** Another app's usage; YouTube's lives in the top-level fields. */
    private fun usageOf(platform: ShortsPlatform): PlatformUsage =
        when (platform) {
            ShortsPlatform.YouTube, ShortsPlatform.Instagram -> instagram
            ShortsPlatform.Facebook -> facebook
            ShortsPlatform.TikTok -> tiktok
        }

    /** One app's view: count, time and lock are that app's, the rest is shared. */
    fun forPlatform(platform: ShortsPlatform): UsageCounter =
        when (platform) {
            ShortsPlatform.YouTube ->
                copy(instagram = PlatformUsage(), facebook = PlatformUsage(), tiktok = PlatformUsage())

            ShortsPlatform.Instagram, ShortsPlatform.Facebook, ShortsPlatform.TikTok -> {
                val usage = usageOf(platform)
                copy(
                    shortsCount = usage.shortsCount,
                    watchTime = usage.watchTime,
                    lock = usage.lock,
                    instagram = PlatformUsage(),
                    facebook = PlatformUsage(),
                    tiktok = PlatformUsage()
                )
            }
        }

    /** Writes back a view produced by [forPlatform] (after the domain changed it). */
    fun withPlatform(
        platform: ShortsPlatform,
        view: UsageCounter
    ): UsageCounter =
        when (platform) {
            ShortsPlatform.YouTube -> view.copy(instagram = instagram, facebook = facebook, tiktok = tiktok)

            ShortsPlatform.Instagram, ShortsPlatform.Facebook, ShortsPlatform.TikTok -> {
                val usage = PlatformUsage(view.shortsCount, view.watchTime, view.lock)
                copy(
                    period = view.period,
                    periodEnds = view.periodEnds,
                    emergencyUnlocks = view.emergencyUnlocks,
                    instagram = if (platform == ShortsPlatform.Instagram) usage else instagram,
                    facebook = if (platform == ShortsPlatform.Facebook) usage else facebook,
                    tiktok = if (platform == ShortsPlatform.TikTok) usage else tiktok
                )
            }
        }
}

/** One app's usage in the current period. Numbers and a deadline only. */
data class PlatformUsage(
    val shortsCount: Int = 0,
    val watchTime: Duration = Duration.ZERO,
    val lock: TrustedDeadline? = null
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
