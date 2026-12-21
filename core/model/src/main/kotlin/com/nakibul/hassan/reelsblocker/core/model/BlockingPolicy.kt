package com.nakibul.hassan.reelsblocker.core.model

import java.time.DayOfWeek
import java.time.Duration
import java.time.LocalTime

/** Everything the user configured. Persisted; the blocking state is derived from it (ARCHITECTURE §1). */
data class BlockingPolicy(
    /** The master switch (F1). */
    val enabled: Boolean = false,
    /** When set, blocking starts once this deadline passes (activation delay, F2). */
    val activation: TrustedDeadline? = null,
    /** YouTube's mode (F17). */
    val mode: BlockMode = BlockMode.BlockAllShorts,
    /** Instagram's mode, set separately from YouTube's (ADR-053). */
    val instagramMode: BlockMode = BlockMode.BlockAllShorts,
    /** Facebook's mode (ADR-058). */
    val facebookMode: BlockMode = BlockMode.BlockAllShorts,
    /** TikTok's mode (ADR-059). */
    val tiktokMode: BlockMode = BlockMode.BlockAllShorts,
    /** Local time at which daily counters reset (F19, default midnight). */
    val dailyResetTime: LocalTime = LocalTime.MIDNIGHT,
    /** Blocking windows (F8). Empty means "always". */
    val schedules: List<Schedule> = emptyList(),
    val lock: LockSettings = LockSettings(),
    /** Which apps' short videos are blocked (ADR-052). Never empty: at least one stays on. */
    val platforms: Set<ShortsPlatform> = ShortsPlatform.entries.toSet(),
    /** YouTube channels blocked by display name, whatever the mode (ADR-073). */
    val blockedChannels: List<String> = emptyList()
) {
    init {
        require(platforms.isNotEmpty()) { "at least one platform must be blocked" }
    }

    fun modeFor(platform: ShortsPlatform): BlockMode =
        when (platform) {
            ShortsPlatform.YouTube -> mode
            ShortsPlatform.Instagram -> instagramMode
            ShortsPlatform.Facebook -> facebookMode
            ShortsPlatform.TikTok -> tiktokMode
        }

    fun withMode(
        platform: ShortsPlatform,
        mode: BlockMode
    ): BlockingPolicy =
        when (platform) {
            ShortsPlatform.YouTube -> copy(mode = mode)
            ShortsPlatform.Instagram -> copy(instagramMode = mode)
            ShortsPlatform.Facebook -> copy(facebookMode = mode)
            ShortsPlatform.TikTok -> copy(tiktokMode = mode)
        }

    /** This policy as seen by one app: [mode] is that app's mode (ADR-053). */
    fun forPlatform(platform: ShortsPlatform): BlockingPolicy = copy(mode = modeFor(platform))
}

/**
 * A weekly blocking window. When [end] is before [start] the window runs overnight into the next
 * day; [days] are the days on which the window *starts*. `start == end` means the whole day.
 */
data class Schedule(val days: Set<DayOfWeek>, val start: LocalTime, val end: LocalTime) {
    init {
        require(days.isNotEmpty()) { "a schedule needs at least one day" }
    }

    val isOvernight: Boolean get() = end < start
    val isAllDay: Boolean get() = end == start
}

/** Who uses the phone (ADR-055): the same blocking, with stricter unlocks and parent wording for a child. */
enum class Audience { Self, Child }

/** Lock / strict-mode settings (F10, F23). */
data class LockSettings(
    /** Turning protection off or relaxing settings needs PIN or biometric. */
    val authRequired: Boolean = false,
    /** Commitment lock: protection can't be turned off until this deadline passes. */
    val commitment: TrustedDeadline? = null,
    /** Emergency unlocks allowed per period (F23). */
    val emergencyUnlocksPerPeriod: Int = DEFAULT_EMERGENCY_UNLOCKS,
    /** A child's phone: with a PIN set, emergency unlocks need the parent's PIN, not a typed phrase. */
    val audience: Audience = Audience.Self
) {
    /** Emergency unlock needs the PIN: a child's phone that has one. */
    val unlockNeedsPin: Boolean get() = audience == Audience.Child && authRequired

    init {
        require(emergencyUnlocksPerPeriod in 0..MAX_EMERGENCY_UNLOCKS) { "emergency unlocks out of range" }
    }

    companion object {
        const val DEFAULT_EMERGENCY_UNLOCKS = 2
        const val MAX_EMERGENCY_UNLOCKS = 10

        /** A commitment lock can never be longer than this, so nobody is trapped (brief §4.2). */
        val MAX_COMMITMENT: Duration = Duration.ofDays(30)
    }
}
