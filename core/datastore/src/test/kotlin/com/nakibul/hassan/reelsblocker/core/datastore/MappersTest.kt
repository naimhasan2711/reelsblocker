package com.nakibul.hassan.reelsblocker.core.datastore

import androidx.datastore.core.CorruptionException
import com.nakibul.hassan.reelsblocker.core.model.BlockMode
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
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.time.DayOfWeek
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

class MappersTest {
    private val deadline =
        TrustedDeadline(
            wallDeadline = Instant.parse("2026-01-05T09:00:00Z"),
            bootCount = 7,
            elapsedDeadline = Duration.ofHours(3),
            checkpointWall = Instant.parse("2026-01-05T08:00:00Z"),
            remainingAtCheckpoint = Duration.ofHours(1)
        )

    private fun BlockingPolicy.roundTrip() = toStored().toModel()

    @Test
    fun blockedChannelsRoundTripAndBadStoredNamesAreDropped() {
        val policy = BlockingPolicy(blockedChannels = listOf("Fixture Channel", "Another"))
        assertEquals(policy, policy.roundTrip())
        val stored =
            StoredPolicy(blockedChannels = listOf(" ", "@Fixture  Channel", "fixture channel", "x".repeat(101)))
        assertEquals(listOf("Fixture Channel"), stored.toModel().blockedChannels)
    }

    @Test
    fun fullPolicyRoundTrips() {
        val policy =
            BlockingPolicy(
                enabled = true,
                activation = deadline,
                mode =
                    BlockMode.ShortsLimit(
                        limit = 7,
                        minWatch = Duration.ofSeconds(5),
                        onLimit = LimitAction.BlockShortsOnly,
                        lockDuration = LockDuration.Cooldown(Duration.ofMinutes(45)),
                        trigger = LimitTrigger.AtLimit,
                        warnAtRemaining = setOf(2)
                    ),
                dailyResetTime = LocalTime.of(4, 30),
                schedules = listOf(
                    Schedule(setOf(DayOfWeek.MONDAY, DayOfWeek.SUNDAY), LocalTime.of(22, 0), LocalTime.of(6, 15))
                ),
                lock = LockSettings(authRequired = true, commitment = deadline, emergencyUnlocksPerPeriod = 3)
            )
        assertEquals(policy, policy.roundTrip())
    }

    @Test
    fun platformChoiceRoundTripsAndDefaultsToBlockingEverything() {
        val youtubeOnly = BlockingPolicy(platforms = setOf(ShortsPlatform.YouTube))
        assertEquals(youtubeOnly.platforms, youtubeOnly.roundTrip().platforms)
        assertEquals(listOf("Instagram", "Facebook", "TikTok"), youtubeOnly.toStored().excludedPlatforms)
        // Existing users (nothing stored) and tampered or unknown values block every platform.
        val all = ShortsPlatform.entries.toSet()
        assertEquals(all, StoredPolicy().toModel().platforms)
        assertEquals(
            all,
            StoredPolicy(excludedPlatforms = listOf("YouTube", "Instagram", "Facebook", "TikTok")).toModel().platforms
        )
        assertEquals(all, StoredPolicy(excludedPlatforms = listOf("Snapchat")).toModel().platforms)
    }

    @Test
    fun instagramModeAndUsageRoundTripAndOlderStoresUseTheYouTubeMode() {
        val policy = BlockingPolicy(mode = BlockMode.ShortsLimit(limit = 5), instagramMode = BlockMode.TimeAllowance())
        assertEquals(policy.instagramMode, policy.roundTrip().instagramMode)
        // Stored before ADR-053: Instagram starts with the same mode as YouTube.
        val older = StoredPolicy(mode = BlockMode.ShortsLimit(limit = 5).toStored()).toModel()
        assertEquals(BlockMode.ShortsLimit(limit = 5), older.instagramMode)
        val counter =
            UsageCounter(
                period = java.time.LocalDate.of(2026, 1, 5),
                shortsCount = 2,
                instagram = PlatformUsage(shortsCount = 4, watchTime = Duration.ofMinutes(3))
            )
        assertEquals(counter, counter.toStored().toModel())
    }

    @Test
    fun everyModeRoundTrips() {
        listOf(
            BlockMode.BlockAllShorts,
            BlockMode.ShortsLimit(),
            BlockMode.TimeAllowance(Duration.ofMinutes(20), LimitAction.LockAllYouTube, Duration.ofMinutes(3))
        ).forEach { mode -> assertEquals(mode, BlockingPolicy(mode = mode).roundTrip().mode) }
    }

    @Test
    fun invalidStoredValuesFallBackSafely() {
        assertEquals(BlockMode.BlockAllShorts, StoredMode(kind = 1, limit = 0).toModel())
        assertEquals(BlockMode.BlockAllShorts, StoredMode(kind = 2, allowanceMillis = 0).toModel())
        assertEquals(BlockMode.BlockAllShorts, StoredMode(kind = 9).toModel())
        assertEquals(
            LimitAction.LockAllYouTube,
            (StoredMode(kind = 1, limitAction = 42).toModel() as BlockMode.ShortsLimit).onLimit
        )
        assertNull(StoredSchedule(daysMask = 0).toModelOrNull())
        val badLock = StoredPolicy(lock = StoredLock(authRequired = true, emergencyUnlocksPerPeriod = 99)).toModel()
        assertEquals(LockSettings(authRequired = true), badLock.lock)
        assertEquals(LocalTime.of(0, 30), StoredPolicy(dailyResetMinute = 24 * 60 + 30).toModel().dailyResetTime)
        assertEquals(Duration.ZERO, StoredDeadline(remainingMillis = -5).toModel().remainingAtCheckpoint)
    }

    @Test
    fun counterRoundTripsAndAbsentCounterIsNull() {
        val counter =
            UsageCounter(
                period = LocalDate.of(2026, 1, 5),
                periodEnds = deadline,
                shortsCount = 4,
                watchTime = Duration.ofMinutes(9),
                lock = deadline,
                emergencyUnlocks = 1
            )
        assertEquals(counter, counter.toStored().toModel())
        assertNull((null as UsageCounter?).toStored().toModel())
        assertEquals(0, StoredCounter(present = true, shortsCount = -3).toModel()?.shortsCount)
    }

    @Test
    fun serializerWritesAndReadsProtobuf() =
        runTest {
            val serializer = ProtoSerializer(StoredPolicy.serializer(), StoredPolicy())
            val out = ByteArrayOutputStream()
            val value = BlockingPolicy(enabled = true, mode = BlockMode.ShortsLimit(limit = 3)).toStored()
            serializer.writeTo(value, out)
            assertEquals(value, serializer.readFrom(ByteArrayInputStream(out.toByteArray())))
            assertEquals(StoredPolicy(), serializer.defaultValue)
        }

    @Test
    fun corruptedBytesRaiseCorruption() {
        val serializer = ProtoSerializer(StoredPolicy.serializer(), StoredPolicy())
        assertThrows(CorruptionException::class.java) {
            kotlinx.coroutines.runBlocking { serializer.readFrom(ByteArrayInputStream(byteArrayOf(0x0A, 0x7F, 0x01))) }
        }
    }
}
