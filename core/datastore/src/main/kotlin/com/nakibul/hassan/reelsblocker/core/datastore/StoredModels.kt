package com.nakibul.hassan.reelsblocker.core.datastore

import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.Serializable
import kotlinx.serialization.protobuf.ProtoNumber

/*
 * On-disk schema (ADR-032). Protocol Buffers wire format via kotlinx.serialization: field numbers
 * are the contract, so never reuse or renumber them; add new fields with new numbers and defaults.
 * Contains settings and numbers only — never titles, URLs or video IDs (THREAT_MODEL I1). The only
 * text is what the user typed as settings: blocked channel names (ADR-073).
 */

@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class StoredDeadline(
    @ProtoNumber(1) val wallMillis: Long = 0,
    @ProtoNumber(2) val bootCount: Int = 0,
    @ProtoNumber(3) val elapsedMillis: Long = 0,
    @ProtoNumber(4) val checkpointWallMillis: Long = 0,
    @ProtoNumber(5) val remainingMillis: Long = 0
)

@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class StoredMode(
    /** 0 = block all Shorts, 1 = Shorts limit, 2 = time allowance. */
    @ProtoNumber(1) val kind: Int = 0,
    @ProtoNumber(2) val limit: Int = 10,
    @ProtoNumber(3) val minWatchMillis: Long = 2_000,
    /** 0 = lock all of YouTube, 1 = block only Shorts. */
    @ProtoNumber(4) val limitAction: Int = 0,
    /** 0 = until daily reset, 1 = cooldown. */
    @ProtoNumber(5) val lockKind: Int = 0,
    @ProtoNumber(6) val cooldownMillis: Long = 0,
    /** 0 = on the next unseen Short, 1 = right after the Nth. */
    @ProtoNumber(7) val trigger: Int = 0,
    @ProtoNumber(8) val warnAtRemaining: List<Int> = DEFAULT_WARN_AT_REMAINING,
    @ProtoNumber(9) val allowanceMillis: Long = DEFAULT_ALLOWANCE_MILLIS,
    @ProtoNumber(10) val allowanceAction: Int = 1,
    @ProtoNumber(11) val allowanceWarnMillis: Long = DEFAULT_ALLOWANCE_WARN_MILLIS
)

@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class StoredSchedule(
    /** Bit 0 = Monday … bit 6 = Sunday. */
    @ProtoNumber(1) val daysMask: Int = 0,
    @ProtoNumber(2) val startMinute: Int = 0,
    @ProtoNumber(3) val endMinute: Int = 0
)

@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class StoredLock(
    @ProtoNumber(1) val authRequired: Boolean = false,
    @ProtoNumber(2) val commitment: StoredDeadline? = null,
    @ProtoNumber(3) val emergencyUnlocksPerPeriod: Int = 2,
    /** [Audience] by name (ADR-055); absent or unknown means the phone's owner. */
    @ProtoNumber(4) val audience: String = ""
)

@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class StoredPolicy(
    @ProtoNumber(1) val enabled: Boolean = false,
    @ProtoNumber(2) val activation: StoredDeadline? = null,
    @ProtoNumber(3) val mode: StoredMode = StoredMode(),
    @ProtoNumber(4) val dailyResetMinute: Int = 0,
    @ProtoNumber(5) val schedules: List<StoredSchedule> = emptyList(),
    @ProtoNumber(6) val lock: StoredLock = StoredLock(),
    /**
     * Platforms the user switched off, by enum name (ADR-052). Stored as exclusions so existing
     * users, and platforms added later, are blocked by default.
     */
    @ProtoNumber(7) val excludedPlatforms: List<String> = emptyList(),
    /** Instagram's mode (ADR-053); absent in older stores, which then use [mode] for both. */
    @ProtoNumber(8) val instagramMode: StoredMode? = null,
    /** Facebook's mode (ADR-058); absent in older stores, which then use [mode]. */
    @ProtoNumber(9) val facebookMode: StoredMode? = null,
    /** TikTok's mode (ADR-059); absent in older stores, which then use [mode]. */
    @ProtoNumber(10) val tiktokMode: StoredMode? = null,
    /** Blocked YouTube channel names the user typed (ADR-073): settings, not viewing history. */
    @ProtoNumber(11) val blockedChannels: List<String> = emptyList()
)

@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class StoredCounter(
    /** False until the first usage is recorded. */
    @ProtoNumber(1) val present: Boolean = false,
    @ProtoNumber(2) val periodEpochDay: Long = 0,
    @ProtoNumber(3) val periodEnds: StoredDeadline? = null,
    @ProtoNumber(4) val shortsCount: Int = 0,
    @ProtoNumber(5) val watchMillis: Long = 0,
    @ProtoNumber(6) val lock: StoredDeadline? = null,
    @ProtoNumber(7) val emergencyUnlocks: Int = 0,
    /** Instagram's own usage (ADR-053). */
    @ProtoNumber(8) val instagramShortsCount: Int = 0,
    @ProtoNumber(9) val instagramWatchMillis: Long = 0,
    @ProtoNumber(10) val instagramLock: StoredDeadline? = null,
    /** Facebook's own usage (ADR-058). */
    @ProtoNumber(11) val facebookShortsCount: Int = 0,
    @ProtoNumber(12) val facebookWatchMillis: Long = 0,
    @ProtoNumber(13) val facebookLock: StoredDeadline? = null,
    /** TikTok's own usage (ADR-059). */
    @ProtoNumber(14) val tiktokShortsCount: Int = 0,
    @ProtoNumber(15) val tiktokWatchMillis: Long = 0,
    @ProtoNumber(16) val tiktokLock: StoredDeadline? = null
)

/** App preferences (`datastore/prefs.pb`, backed up). */
@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class StoredPreferences(
    @ProtoNumber(1) val onboardingCompleted: Boolean = false,
    @ProtoNumber(2) val dynamicColor: Boolean = false,
    @ProtoNumber(3) val reduceMotion: Boolean = false,
    /** Stored inverted so a missing field keeps the default (alerts on). */
    @ProtoNumber(4) val protectionAlertsOff: Boolean = false,
    @ProtoNumber(5) val reduceTransparency: Boolean = false,
    /** Keep-alive notification (ADR-056): 0 = phone default, 1 = on, 2 = off. */
    @ProtoNumber(6) val keepAlive: Int = 0,
    @ProtoNumber(7) val recentsTipSeen: Boolean = false
)

/** PIN hash and attempt bookkeeping (`datastore/pin.pb`, never backed up). No PIN when [hash] is empty. */
@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class StoredPin(
    @ProtoNumber(1) val hash: ByteArray = ByteArray(0),
    @ProtoNumber(2) val salt: ByteArray = ByteArray(0),
    @ProtoNumber(3) val iterations: Int = 0,
    @ProtoNumber(4) val failedAttempts: Int = 0,
    @ProtoNumber(5) val lockedUntil: StoredDeadline? = null
) {
    val isSet: Boolean get() = hash.isNotEmpty()

    override fun equals(other: Any?): Boolean =
        other is StoredPin &&
            hash.contentEquals(other.hash) &&
            salt.contentEquals(other.salt) &&
            iterations == other.iterations &&
            failedAttempts == other.failedAttempts &&
            lockedUntil == other.lockedUntil

    override fun hashCode(): Int = arrayOf(
        hash.contentHashCode(),
        salt.contentHashCode(),
        iterations,
        failedAttempts,
        lockedUntil
    ).contentHashCode()
}

private const val MILLIS_PER_MINUTE = 60_000L

/** Defaults match `core:model` (ShortsLimit / TimeAllowance); used when a field was never written. */
private val DEFAULT_WARN_AT_REMAINING = listOf(3, 1)
private const val DEFAULT_ALLOWANCE_MILLIS = 15 * MILLIS_PER_MINUTE
private const val DEFAULT_ALLOWANCE_WARN_MILLIS = 2 * MILLIS_PER_MINUTE
