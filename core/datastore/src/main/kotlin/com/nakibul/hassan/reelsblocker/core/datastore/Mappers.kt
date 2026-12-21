package com.nakibul.hassan.reelsblocker.core.datastore

import com.nakibul.hassan.reelsblocker.core.model.Audience
import com.nakibul.hassan.reelsblocker.core.model.BlockMode
import com.nakibul.hassan.reelsblocker.core.model.BlockedChannels
import com.nakibul.hassan.reelsblocker.core.model.BlockingPolicy
import com.nakibul.hassan.reelsblocker.core.model.LimitAction
import com.nakibul.hassan.reelsblocker.core.model.LimitTrigger
import com.nakibul.hassan.reelsblocker.core.model.LockDuration
import com.nakibul.hassan.reelsblocker.core.model.LockSettings
import com.nakibul.hassan.reelsblocker.core.model.PlatformUsage
import com.nakibul.hassan.reelsblocker.core.model.Schedule
import com.nakibul.hassan.reelsblocker.core.model.ShortsPlatform
import com.nakibul.hassan.reelsblocker.core.model.TrustedDeadline
import com.nakibul.hassan.reelsblocker.core.model.UsageCounter
import java.time.DayOfWeek
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime

/*
 * Model ↔ stored mapping. Reading is defensive: a value the domain model rejects (corrupted or
 * hand-edited file) falls back to the safe default for that part instead of crashing the service.
 */

private const val MINUTES_PER_DAY = 24 * 60

internal fun TrustedDeadline.toStored() =
    StoredDeadline(
        wallMillis = wallDeadline.toEpochMilli(),
        bootCount = bootCount,
        elapsedMillis = elapsedDeadline.toMillis(),
        checkpointWallMillis = checkpointWall.toEpochMilli(),
        remainingMillis = remainingAtCheckpoint.toMillis()
    )

internal fun StoredDeadline.toModel() =
    TrustedDeadline(
        wallDeadline = Instant.ofEpochMilli(wallMillis),
        bootCount = bootCount,
        elapsedDeadline = Duration.ofMillis(elapsedMillis),
        checkpointWall = Instant.ofEpochMilli(checkpointWallMillis),
        remainingAtCheckpoint = Duration.ofMillis(remainingMillis.coerceAtLeast(0))
    )

internal fun BlockMode.toStored(): StoredMode =
    when (this) {
        BlockMode.BlockAllShorts -> StoredMode(kind = 0)

        is BlockMode.ShortsLimit ->
            StoredMode(
                kind = 1,
                limit = limit,
                minWatchMillis = minWatch.toMillis(),
                limitAction = onLimit.ordinal,
                lockKind = if (lockDuration is LockDuration.Cooldown) 1 else 0,
                cooldownMillis = (lockDuration as? LockDuration.Cooldown)?.duration?.toMillis() ?: 0,
                trigger = trigger.ordinal,
                warnAtRemaining = warnAtRemaining.sortedDescending()
            )

        is BlockMode.TimeAllowance ->
            StoredMode(
                kind = 2,
                allowanceMillis = allowance.toMillis(),
                allowanceAction = onLimit.ordinal,
                allowanceWarnMillis = warnAtRemaining.toMillis()
            )
    }

internal fun StoredMode.toModel(): BlockMode =
    runCatching {
        when (kind) {
            1 ->
                BlockMode.ShortsLimit(
                    limit = limit,
                    minWatch = Duration.ofMillis(minWatchMillis),
                    onLimit = enumAt(limitAction, LimitAction.LockAllYouTube),
                    lockDuration =
                        if (lockKind ==
                            1
                        ) {
                            LockDuration.Cooldown(Duration.ofMillis(cooldownMillis))
                        } else {
                            LockDuration.UntilDailyReset
                        },
                    trigger = enumAt(trigger, LimitTrigger.OnNextShort),
                    warnAtRemaining = warnAtRemaining.toSet()
                )

            2 ->
                BlockMode.TimeAllowance(
                    allowance = Duration.ofMillis(allowanceMillis),
                    onLimit = enumAt(allowanceAction, LimitAction.BlockShortsOnly),
                    warnAtRemaining = Duration.ofMillis(allowanceWarnMillis)
                )

            else -> BlockMode.BlockAllShorts
        }
    }.getOrDefault(BlockMode.BlockAllShorts)

internal fun Schedule.toStored() =
    StoredSchedule(
        daysMask = days.fold(0) { mask, day -> mask or (1 shl (day.value - 1)) },
        startMinute = start.hour * 60 + start.minute,
        endMinute = end.hour * 60 + end.minute
    )

internal fun StoredSchedule.toModelOrNull(): Schedule? =
    runCatching {
        Schedule(
            days = DayOfWeek.entries.filter { daysMask and (1 shl (it.value - 1)) != 0 }.toSet(),
            start = minuteToTime(startMinute),
            end = minuteToTime(endMinute)
        )
    }.getOrNull()

internal fun BlockingPolicy.toStored() =
    StoredPolicy(
        enabled = enabled,
        activation = activation?.toStored(),
        mode = mode.toStored(),
        instagramMode = instagramMode.toStored(),
        facebookMode = facebookMode.toStored(),
        tiktokMode = tiktokMode.toStored(),
        dailyResetMinute = dailyResetTime.hour * 60 + dailyResetTime.minute,
        schedules = schedules.map { it.toStored() },
        lock =
            StoredLock(
                authRequired = lock.authRequired,
                commitment = lock.commitment?.toStored(),
                emergencyUnlocksPerPeriod = lock.emergencyUnlocksPerPeriod,
                audience = lock.audience.name
            ),
        excludedPlatforms = (ShortsPlatform.entries - platforms).map { it.name },
        blockedChannels = blockedChannels
    )

internal fun StoredPolicy.toModel() =
    BlockingPolicy(
        enabled = enabled,
        activation = activation?.toModel(),
        mode = mode.toModel(),
        instagramMode = (instagramMode ?: mode).toModel(),
        facebookMode = (facebookMode ?: mode).toModel(),
        tiktokMode = (tiktokMode ?: mode).toModel(),
        dailyResetTime = minuteToTime(dailyResetMinute),
        schedules = schedules.mapNotNull { it.toModelOrNull() },
        lock =
            runCatching {
                LockSettings(lock.authRequired, lock.commitment?.toModel(), lock.emergencyUnlocksPerPeriod)
            }.getOrElse { LockSettings(authRequired = lock.authRequired, commitment = lock.commitment?.toModel()) }
                .copy(audience = Audience.entries.firstOrNull { it.name == lock.audience } ?: Audience.Self),
        // Unknown names are ignored; a tampered "everything excluded" falls back to blocking all.
        platforms =
            (ShortsPlatform.entries.toSet() - excludedPlatforms.mapNotNull(::platformOrNull).toSet())
                .ifEmpty { ShortsPlatform.entries.toSet() },
        // Re-normalized so a hand-edited or older store can't hold blank, huge or duplicate names.
        blockedChannels = blockedChannels.fold(emptyList(), BlockedChannels::add)
    )

private fun platformOrNull(name: String): ShortsPlatform? = ShortsPlatform.entries.firstOrNull { it.name == name }

internal fun UsageCounter?.toStored(): StoredCounter =
    if (this == null) {
        StoredCounter()
    } else {
        StoredCounter(
            present = true,
            periodEpochDay = period.toEpochDay(),
            periodEnds = periodEnds?.toStored(),
            shortsCount = shortsCount,
            watchMillis = watchTime.toMillis(),
            lock = lock?.toStored(),
            emergencyUnlocks = emergencyUnlocks,
            instagramShortsCount = instagram.shortsCount,
            instagramWatchMillis = instagram.watchTime.toMillis(),
            instagramLock = instagram.lock?.toStored(),
            facebookShortsCount = facebook.shortsCount,
            facebookWatchMillis = facebook.watchTime.toMillis(),
            facebookLock = facebook.lock?.toStored(),
            tiktokShortsCount = tiktok.shortsCount,
            tiktokWatchMillis = tiktok.watchTime.toMillis(),
            tiktokLock = tiktok.lock?.toStored()
        )
    }

internal fun StoredCounter.toModel(): UsageCounter? =
    if (!present) {
        null
    } else {
        UsageCounter(
            period = LocalDate.ofEpochDay(periodEpochDay),
            periodEnds = periodEnds?.toModel(),
            shortsCount = shortsCount.coerceAtLeast(0),
            watchTime = Duration.ofMillis(watchMillis.coerceAtLeast(0)),
            lock = lock?.toModel(),
            emergencyUnlocks = emergencyUnlocks.coerceAtLeast(0),
            instagram =
                PlatformUsage(
                    shortsCount = instagramShortsCount.coerceAtLeast(0),
                    watchTime = Duration.ofMillis(instagramWatchMillis.coerceAtLeast(0)),
                    lock = instagramLock?.toModel()
                ),
            facebook =
                PlatformUsage(
                    shortsCount = facebookShortsCount.coerceAtLeast(0),
                    watchTime = Duration.ofMillis(facebookWatchMillis.coerceAtLeast(0)),
                    lock = facebookLock?.toModel()
                ),
            tiktok =
                PlatformUsage(
                    shortsCount = tiktokShortsCount.coerceAtLeast(0),
                    watchTime = Duration.ofMillis(tiktokWatchMillis.coerceAtLeast(0)),
                    lock = tiktokLock?.toModel()
                )
        )
    }

private fun minuteToTime(minute: Int): LocalTime = LocalTime.of(0, 0).plusMinutes(minute.mod(MINUTES_PER_DAY).toLong())

private inline fun <reified E : Enum<E>> enumAt(
    ordinal: Int,
    fallback: E
): E = enumValues<E>().getOrElse(ordinal) { fallback }
