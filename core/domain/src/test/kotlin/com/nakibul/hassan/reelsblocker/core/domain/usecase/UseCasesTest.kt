package com.nakibul.hassan.reelsblocker.core.domain.usecase

import app.cash.turbine.test
import com.nakibul.hassan.reelsblocker.core.common.result.Outcome
import com.nakibul.hassan.reelsblocker.core.domain.auth.AuthSession
import com.nakibul.hassan.reelsblocker.core.domain.protection.EmergencyUnlockDenied
import com.nakibul.hassan.reelsblocker.core.domain.protection.ProtectionDecision
import com.nakibul.hassan.reelsblocker.core.domain.protection.ProtectionGuard
import com.nakibul.hassan.reelsblocker.core.domain.state.BlockingStateCalculator
import com.nakibul.hassan.reelsblocker.core.domain.time.TrustedClock
import com.nakibul.hassan.reelsblocker.core.domain.usage.UsageCounterReducer
import com.nakibul.hassan.reelsblocker.core.model.Audience
import com.nakibul.hassan.reelsblocker.core.model.BlockMode
import com.nakibul.hassan.reelsblocker.core.model.BlockingPolicy
import com.nakibul.hassan.reelsblocker.core.model.BlockingState
import com.nakibul.hassan.reelsblocker.core.model.LimitAction
import com.nakibul.hassan.reelsblocker.core.model.LockSettings
import com.nakibul.hassan.reelsblocker.core.model.ShortsPlatform
import com.nakibul.hassan.reelsblocker.core.model.UsageEffect
import com.nakibul.hassan.reelsblocker.core.model.UsageEvent
import com.nakibul.hassan.reelsblocker.core.testing.FakePinRepository
import com.nakibul.hassan.reelsblocker.core.testing.FakePolicyRepository
import com.nakibul.hassan.reelsblocker.core.testing.FakeTimeChangeSignal
import com.nakibul.hassan.reelsblocker.core.testing.FakeTimeSource
import com.nakibul.hassan.reelsblocker.core.testing.FakeUsageCounterRepository
import java.time.Duration
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class UseCasesTest {
    private val time = FakeTimeSource()
    private val clock = TrustedClock(time)
    private val reducer = UsageCounterReducer(clock)
    private val guard = ProtectionGuard(clock)
    private val policies = FakePolicyRepository()
    private val counters = FakeUsageCounterRepository()
    private val timeChanges = FakeTimeChangeSignal()

    private val observe =
        ObserveBlockingStateUseCase(policies, counters, timeChanges, BlockingStateCalculator(clock, reducer))
    private val turnOn = TurnProtectionOnUseCase(policies, clock)
    private val turnOff = TurnProtectionOffUseCase(policies, guard)
    private val setMode = SetBlockModeUseCase(policies, guard)
    private val setPlatform = SetPlatformBlockedUseCase(policies, guard)
    private val record = RecordUsageEventUseCase(policies, counters, reducer)
    private val emergency = EmergencyUnlockUseCase(policies, counters, reducer, guard)
    private val setAudience =
        SetAudienceUseCase(policies, GuardedPolicyUpdate(policies, guard, AuthSession(FakePinRepository("1234"), time)))
    private val checkpoint = CheckpointDeadlinesUseCase(policies, counters, clock)

    /** Keeps the fake wall/elapsed clocks in step with the coroutine test scheduler. */
    private fun TestScope.advance(duration: Duration) {
        time.advance(duration)
        advanceTimeBy(duration.toMillis())
    }

    @Test
    fun `state flow moves from Pending to Active exactly when the delay ends`() =
        runTest {
            observe().test {
                assertEquals(BlockingState.Off, awaitItem())
                turnOn(Duration.ofMinutes(15))
                assertEquals(BlockingState.Pending(Duration.ofMinutes(15)), awaitItem())
                advance(Duration.ofMinutes(15))
                assertEquals(BlockingState.Active.AllShorts, awaitItem())
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun `state flow re-evaluates on a time change signal`() =
        runTest {
            policies.update { it.copy(enabled = true, mode = BlockMode.ShortsLimit(limit = 2)) }
            observe().test {
                assertTrue(awaitItem() is BlockingState.Active.Counting)
                record(UsageEvent.ShortViewed)
                record(UsageEvent.ShortViewed)
                record(UsageEvent.UnseenShortAtLimit)
                // Intermediate counts may be conflated; the flow must end in LockedOut.
                var state = awaitItem()
                while (state !is BlockingState.LockedOut) state = awaitItem()
                timeChanges.emitChange()
                expectNoEvents() // same state after re-evaluation: distinct
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun `turning on immediately has no activation deadline`() =
        runTest {
            turnOn(Duration.ZERO)
            assertTrue(policies.policy.value.enabled)
            assertNull(policies.policy.value.activation)
            assertTrue(runCatching { turnOn(Duration.ofHours(25)) }.exceptionOrNull() is IllegalArgumentException)
            assertTrue(runCatching { turnOn(Duration.ofSeconds(-1)) }.exceptionOrNull() is IllegalArgumentException)
        }

    @Test
    fun `turning off respects PIN and commitment`() =
        runTest {
            policies.update { it.copy(enabled = true, lock = LockSettings(authRequired = true)) }
            assertEquals(Outcome.Failure(ProtectionDecision.NeedsAuthentication), turnOff(authenticated = false))
            assertTrue(policies.policy.value.enabled)
            assertEquals(Outcome.Success(Unit), turnOff(authenticated = true))
            assertEquals(false, policies.policy.value.enabled)
        }

    @Test
    fun `on a child's phone with a PIN, emergency unlock needs the PIN and going back to myself is guarded`() =
        runTest {
            policies.update {
                BlockingPolicy(
                    enabled = true,
                    mode = BlockMode.ShortsLimit(limit = 1, minWatch = Duration.ZERO),
                    lock = LockSettings(authRequired = true, audience = Audience.Child)
                )
            }
            record(UsageEvent.ShortViewed, ShortsPlatform.YouTube)
            record(UsageEvent.UnseenShortAtLimit, ShortsPlatform.YouTube)
            assertEquals(Outcome.Failure(EmergencyUnlockDenied.NeedsPin), emergency(false))
            assertEquals(Outcome.Success(Unit), emergency(true))
            assertEquals(Outcome.Failure(ProtectionDecision.NeedsAuthentication), setAudience(Audience.Self))
            policies.update { it.copy(lock = it.lock.copy(audience = Audience.Self)) }
            // Making it a child's phone only adds protection: never guarded.
            assertEquals(Outcome.Success(Unit), setAudience(Audience.Child))
        }

    @Test
    fun `each app has its own mode, count and lock, and one emergency unlock clears both`() =
        runTest {
            policies.update {
                BlockingPolicy(
                    enabled = true,
                    mode = BlockMode.ShortsLimit(limit = 3, minWatch = Duration.ZERO),
                    instagramMode = BlockMode.ShortsLimit(limit = 1, minWatch = Duration.ZERO)
                )
            }
            record(UsageEvent.ShortViewed, ShortsPlatform.Instagram)
            record(UsageEvent.UnseenShortAtLimit, ShortsPlatform.Instagram)
            record(UsageEvent.ShortViewed, ShortsPlatform.YouTube)
            val counter = checkNotNull(counters.counter.value)
            assertEquals(1, counter.shortsCount)
            assertEquals(1, counter.instagram.shortsCount)
            assertNotNull(counter.instagram.lock)
            assertNull(counter.lock)
            val states = observe.all().first()
            assertTrue(states.instagram is BlockingState.LockedOut)
            assertTrue(states.youtube is BlockingState.Active.Counting)
            assertEquals(Outcome.Success(Unit), emergency())
            val unlocked = checkNotNull(counters.counter.value)
            assertNull(unlocked.instagram.lock)
            assertEquals(0, unlocked.instagram.shortsCount)
            assertEquals(1, unlocked.shortsCount)
            assertEquals(1, unlocked.emergencyUnlocks)
            // Changing Instagram's mode leaves YouTube's alone.
            setMode(BlockMode.BlockAllShorts, authenticated = true, platform = ShortsPlatform.Instagram)
            val policy = policies.policy.value
            assertEquals(BlockMode.ShortsLimit(limit = 3, minWatch = Duration.ZERO), policy.mode)
            assertEquals(BlockMode.BlockAllShorts, policy.instagramMode)
        }

    @Test
    fun `apps can be blocked separately, never all switched off, and removing one is guarded`() =
        runTest {
            val youtube = ShortsPlatform.YouTube
            val instagram = ShortsPlatform.Instagram
            assertEquals(ShortsPlatform.entries.toSet(), policies.policy.value.platforms)
            policies.update {
                it.copy(enabled = true, lock = LockSettings(authRequired = true), platforms = setOf(youtube, instagram))
            }
            // Relaxing while on needs the PIN.
            val denied = setPlatform(instagram, blocked = false, authenticated = false)
            assertEquals(Outcome.Failure(ProtectionDecision.NeedsAuthentication), denied)
            assertEquals(Outcome.Success(Unit), setPlatform(instagram, blocked = false, authenticated = true))
            assertEquals(setOf(youtube), policies.policy.value.platforms)
            // The last app stays on.
            assertEquals(Outcome.Success(Unit), setPlatform(youtube, blocked = false, authenticated = true))
            assertEquals(setOf(youtube), policies.policy.value.platforms)
            // Adding an app strengthens protection: no PIN needed, even under a commitment lock.
            val commitment = clock.deadlineAfter(Duration.ofHours(1))
            policies.update { it.copy(lock = LockSettings(authRequired = true, commitment = commitment)) }
            assertEquals(Outcome.Success(Unit), setPlatform(instagram, blocked = true, authenticated = false))
            assertEquals(setOf(youtube, instagram), policies.policy.value.platforms)
            val locked = setPlatform(youtube, blocked = false, authenticated = true)
            assertTrue((locked as Outcome.Failure).error is ProtectionDecision.DeniedByCommitment)
        }

    @Test
    fun `changing mode while on needs authorization, while off it does not`() =
        runTest {
            val commitment = clock.deadlineAfter(Duration.ofHours(1))
            policies.update { it.copy(enabled = true, lock = LockSettings(commitment = commitment)) }
            val denied = setMode(BlockMode.ShortsLimit(), authenticated = true)
            assertTrue((denied as Outcome.Failure).error is ProtectionDecision.DeniedByCommitment)

            policies.update { it.copy(enabled = false) }
            assertEquals(Outcome.Success(Unit), setMode(BlockMode.ShortsLimit(), authenticated = false))
            assertEquals(BlockMode.ShortsLimit(), policies.policy.value.mode)

            policies.update { it.copy(enabled = true, lock = LockSettings()) }
            assertEquals(Outcome.Success(Unit), setMode(BlockMode.BlockAllShorts, authenticated = false))
        }

    @Test
    fun `recording usage persists the counter and returns effects`() =
        runTest {
            policies.update { it.copy(enabled = true, mode = BlockMode.ShortsLimit(limit = 4)) }
            assertEquals(listOf(UsageEffect.Warning(3, null)), record(UsageEvent.ShortViewed))
            assertEquals(emptyList<UsageEffect>(), record(UsageEvent.ShortViewed))
            assertEquals(listOf(UsageEffect.Warning(1, null)), record(UsageEvent.ShortViewed))
            assertEquals(3, counters.counter.value?.shortsCount)
        }

    @Test
    fun `limit lock, emergency unlock, and its budget`() =
        runTest {
            policies.update {
                it.copy(
                    enabled = true,
                    mode = BlockMode.ShortsLimit(limit = 1),
                    lock = LockSettings(emergencyUnlocksPerPeriod = 1)
                )
            }
            record(UsageEvent.ShortViewed)
            val effects = record(UsageEvent.UnseenShortAtLimit)
            assertTrue(effects.single() is UsageEffect.LimitReached)
            assertEquals(LimitAction.LockAllYouTube, (effects.single() as UsageEffect.LimitReached).action)
            assertNotNull(counters.counter.value?.lock)

            assertEquals(Outcome.Success(Unit), emergency())
            assertNull(counters.counter.value?.lock)
            assertEquals(Outcome.Failure(EmergencyUnlockDenied.NotLocked), emergency())

            record(UsageEvent.ShortViewed)
            record(UsageEvent.UnseenShortAtLimit)
            assertEquals(Outcome.Failure(EmergencyUnlockDenied.PeriodLimitReached), emergency())
        }

    @Test
    fun `emergency unlock without any counter reports not locked`() =
        runTest {
            assertEquals(Outcome.Failure(EmergencyUnlockDenied.NotLocked), emergency())
        }

    @Test
    fun `checkpoint re-anchors every stored deadline to the current boot`() =
        runTest {
            checkpoint() // nothing stored yet: no-op
            assertNull(counters.counter.value)

            policies.update {
                it.copy(
                    enabled = true,
                    activation = clock.deadlineAfter(Duration.ofMinutes(30)),
                    mode = BlockMode.ShortsLimit(limit = 1),
                    lock = LockSettings(commitment = clock.deadlineAfter(Duration.ofHours(2)))
                )
            }
            record(UsageEvent.ShortViewed)
            record(UsageEvent.UnseenShortAtLimit)
            time.reboot(downtime = Duration.ofMinutes(10))
            checkpoint()

            val policy = policies.policy.value
            assertEquals(time.bootCount(), policy.activation?.bootCount)
            assertEquals(Duration.ofMinutes(20), clock.remaining(checkNotNull(policy.activation)))
            assertEquals(time.bootCount(), policy.lock.commitment?.bootCount)
            val counter = checkNotNull(counters.counter.value)
            assertEquals(time.bootCount(), counter.lock?.bootCount)
            assertEquals(time.bootCount(), counter.periodEnds?.bootCount)
        }

    @Test
    fun `default policy has sensible values`() {
        val policy = BlockingPolicy()
        assertEquals(false, policy.enabled)
        assertEquals(BlockMode.BlockAllShorts, policy.mode)
    }
}
