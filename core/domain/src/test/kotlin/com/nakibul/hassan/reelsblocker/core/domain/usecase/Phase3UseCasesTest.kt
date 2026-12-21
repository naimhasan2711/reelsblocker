package com.nakibul.hassan.reelsblocker.core.domain.usecase

import app.cash.turbine.test
import com.nakibul.hassan.reelsblocker.core.common.result.Outcome
import com.nakibul.hassan.reelsblocker.core.domain.auth.AuthSession
import com.nakibul.hassan.reelsblocker.core.domain.protection.InvalidCommitmentDuration
import com.nakibul.hassan.reelsblocker.core.domain.protection.ProtectionDecision
import com.nakibul.hassan.reelsblocker.core.domain.protection.ProtectionGuard
import com.nakibul.hassan.reelsblocker.core.domain.time.TrustedClock
import com.nakibul.hassan.reelsblocker.core.model.BlockMode
import com.nakibul.hassan.reelsblocker.core.model.BlockedChannels
import com.nakibul.hassan.reelsblocker.core.model.BlockingPolicy
import com.nakibul.hassan.reelsblocker.core.model.DailyStats
import com.nakibul.hassan.reelsblocker.core.model.LockSettings
import com.nakibul.hassan.reelsblocker.core.model.Schedule
import com.nakibul.hassan.reelsblocker.core.model.StatsDelta
import com.nakibul.hassan.reelsblocker.core.testing.FakePinRepository
import com.nakibul.hassan.reelsblocker.core.testing.FakePolicyRepository
import com.nakibul.hassan.reelsblocker.core.testing.FakeStatsRepository
import com.nakibul.hassan.reelsblocker.core.testing.FakeTimeSource
import java.time.DayOfWeek
import java.time.Duration
import java.time.LocalDate
import java.time.LocalTime
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test

class Phase3UseCasesTest {
    private val time = FakeTimeSource()
    private val clock = TrustedClock(time)
    private val guard = ProtectionGuard(clock)
    private val policies = FakePolicyRepository()
    private val pins = FakePinRepository()
    private val session = AuthSession(pins, time)
    private val guarded = GuardedPolicyUpdate(policies, guard, session)

    @Nested
    inner class Pin {
        private val verify = VerifyPinUseCase(pins, clock, session)
        private val setPin = SetPinUseCase(pins, policies, session)
        private val removePin = RemovePinUseCase(pins, policies, guard, session)

        @Test
        fun `rules accept 4 to 8 digits and escalate lockouts`() {
            assertTrue(PinRules.isValid("1234"))
            assertTrue(PinRules.isValid("12345678"))
            assertFalse(PinRules.isValid("123"))
            assertFalse(PinRules.isValid("123456789"))
            assertFalse(PinRules.isValid("12a4"))
            assertNull(PinRules.lockoutAfter(0))
            assertNull(PinRules.lockoutAfter(4))
            assertEquals(Duration.ofSeconds(30), PinRules.lockoutAfter(5))
            assertEquals(Duration.ofSeconds(60), PinRules.lockoutAfter(10))
            assertEquals(Duration.ofHours(1), PinRules.lockoutAfter(100))
        }

        @Test
        fun `setting a PIN requires auth from then on and the session expires`() =
            runTest {
                assertTrue(session.isAuthenticated()) // no PIN: nothing to prove
                assertEquals(Outcome.Failure(PinChangeError.Invalid), setPin("12"))
                assertEquals(Outcome.Success(Unit), setPin("2468"))
                assertTrue(policies.policy.value.lock.authRequired)
                assertTrue(session.isAuthenticated()) // setting it grants a session
                time.advance(AuthSession.SESSION)
                assertFalse(session.isAuthenticated())
                assertEquals(
                    Outcome.Failure(PinChangeError.Denied(ProtectionDecision.NeedsAuthentication)),
                    setPin("1357")
                )
            }

        @Test
        fun `wrong PINs count down, then lock out, and a correct PIN resets`() =
            runTest {
                pins.store("2468")
                repeat(4) { index -> assertEquals(PinCheck.Wrong(4 - index), verify("0000")) }
                assertEquals(PinCheck.LockedOut(Duration.ofSeconds(30)), verify("0000"))
                // Even the right PIN is refused during the lockout.
                assertTrue(verify("2468") is PinCheck.LockedOut)
                time.advance(Duration.ofSeconds(31))
                assertEquals(PinCheck.Accepted, verify("2468"))
                assertEquals(0, pins.attempts.value.failed)
                assertTrue(session.isAuthenticated())
            }

        @Test
        fun `removing the PIN is relaxing and respects commitment`() =
            runTest {
                setPin("2468")
                session.revoke()
                policies.update { it.copy(enabled = true) }
                assertEquals(
                    Outcome.Failure(PinChangeError.Denied(ProtectionDecision.NeedsAuthentication)),
                    removePin()
                )
                verify("2468")
                policies.update { it.copy(lock = it.lock.copy(commitment = clock.deadlineAfter(Duration.ofHours(1)))) }
                assertTrue((removePin() as Outcome.Failure).error is PinChangeError.Denied)
                policies.update { it.copy(lock = it.lock.copy(commitment = null)) }
                assertEquals(Outcome.Success(Unit), removePin())
                assertFalse(pins.isSet.first())
                assertFalse(policies.policy.value.lock.authRequired)
            }
    }

    /** A PIN set through the real flow (which also sets authRequired), with the session closed. */
    private suspend fun lockWithPin() {
        SetPinUseCase(pins, policies, session)("2468")
        session.revoke()
    }

    @Nested
    inner class Settings {
        private val weekdays = Schedule(setOf(DayOfWeek.MONDAY), LocalTime.of(9, 0), LocalTime.of(17, 0))

        @Test
        fun `changes are free while protection is off and guarded while on`() =
            runTest {
                assertEquals(Outcome.Success(Unit), SetSchedulesUseCase(guarded)(listOf(weekdays)))
                assertEquals(listOf(weekdays), policies.policy.value.schedules)

                lockWithPin()
                policies.update { it.copy(enabled = true) }
                assertEquals(
                    Outcome.Failure(ProtectionDecision.NeedsAuthentication),
                    SetDailyResetTimeUseCase(guarded)(LocalTime.of(4, 0))
                )
                session.grant()
                assertEquals(Outcome.Success(Unit), SetDailyResetTimeUseCase(guarded)(LocalTime.of(4, 0)))
                assertEquals(LocalTime.of(4, 0), policies.policy.value.dailyResetTime)
            }

        @Test
        fun `lowering emergency unlocks is always allowed, raising is guarded`() =
            runTest {
                val setUnlocks = SetEmergencyUnlocksUseCase(policies, guarded)
                lockWithPin()
                policies.update { it.copy(enabled = true) }
                assertEquals(Outcome.Success(Unit), setUnlocks(1))
                assertEquals(1, policies.policy.value.lock.emergencyUnlocksPerPeriod)
                assertEquals(Outcome.Failure(ProtectionDecision.NeedsAuthentication), setUnlocks(5))
                session.grant()
                assertEquals(Outcome.Success(Unit), setUnlocks(99))
                assertEquals(LockSettings.MAX_EMERGENCY_UNLOCKS, policies.policy.value.lock.emergencyUnlocksPerPeriod)
            }

        @Test
        fun `blocking a channel is always allowed and normalized, unblocking is guarded (ADR-073)`() =
            runTest {
                val add = AddBlockedChannelUseCase(policies)
                val remove = RemoveBlockedChannelUseCase(guarded)
                lockWithPin()
                policies.update { it.copy(enabled = true) }
                add("  @Fixture   Channel ")
                add("fixture channel")
                add("   ")
                add("x".repeat(BlockedChannels.MAX_NAME_LENGTH + 1))
                assertEquals(listOf("Fixture Channel"), policies.policy.value.blockedChannels)

                assertEquals(Outcome.Failure(ProtectionDecision.NeedsAuthentication), remove("Fixture Channel"))
                assertEquals(listOf("Fixture Channel"), policies.policy.value.blockedChannels)
                session.grant()
                assertEquals(Outcome.Success(Unit), remove("Fixture Channel"))
                assertTrue(policies.policy.value.blockedChannels.isEmpty())

                repeat(BlockedChannels.MAX_CHANNELS + 5) { add("Channel $it") }
                assertEquals(BlockedChannels.MAX_CHANNELS, policies.policy.value.blockedChannels.size)
            }

        @Test
        fun `commitment turns protection on and is never shortened`() =
            runTest {
                val commit = StartCommitmentUseCase(policies, guard, clock)
                assertEquals(Outcome.Failure(InvalidCommitmentDuration), commit(Duration.ofDays(31)))
                assertEquals(Outcome.Success(Unit), commit(Duration.ofDays(2)))
                assertTrue(policies.policy.value.enabled)
                val first = policies.policy.value.lock.commitment
                commit(Duration.ofHours(1))
                assertEquals(first, policies.policy.value.lock.commitment)
                commit(Duration.ofDays(3))
                assertEquals(Duration.ofDays(3), clock.remaining(policies.policy.value.lock.commitment!!))
            }
    }

    @Nested
    inner class Stats {
        private val repository = FakeStatsRepository()
        private val record = RecordStatsUseCase(repository, policies, time)
        private val observe = ObserveStatsUseCase(repository, policies, time)
        private val today = LocalDate.of(2026, 1, 5)

        @Test
        fun `records into the current period and prunes old history once a day`() =
            runTest {
                record(StatsDelta())
                assertTrue(repository.days.isEmpty())
                record(StatsDelta(shortsWatched = 1, watchTime = Duration.ofSeconds(30)))
                record(StatsDelta(shortsBlocked = 2, locks = 1))
                assertEquals(DailyStats(today, 1, Duration.ofSeconds(30), 2, 1), repository.days[today])
                // Nothing is old enough to prune yet.
                assertEquals(null, repository.deletedBefore)
            }

        @Test
        fun `pruning drops at most a week of the oldest history at a time, so a clock jump cannot wipe it`() =
            runTest {
                val old = today.minusDays(RecordStatsUseCase.RETENTION_DAYS + 30)
                repository.put(DailyStats(old, shortsWatched = 1), DailyStats(today.minusDays(1), shortsWatched = 2))
                record(StatsDelta(shortsWatched = 1))
                assertEquals(old.plusDays(RecordStatsUseCase.MAX_PRUNE_DAYS), repository.deletedBefore)
                assertEquals(2, repository.days[today.minusDays(1)]?.shortsWatched)
            }

        @Test
        fun `summary fills gaps and computes the streak against the current goal`() =
            runTest {
                policies.update { BlockingPolicy(mode = BlockMode.ShortsLimit(limit = 5)) }
                repository.put(
                    DailyStats(today.minusDays(4), shortsWatched = 9),
                    DailyStats(today.minusDays(2), shortsWatched = 3, shortsBlocked = 4),
                    DailyStats(today, shortsWatched = 5, watchTime = Duration.ofMinutes(2))
                )
                observe(7).test {
                    val summary = awaitItem()
                    assertEquals(7, summary.days.size)
                    assertEquals(today.minusDays(6), summary.days.first().date)
                    assertEquals(17, summary.totalWatched)
                    assertEquals(4, summary.totalBlocked)
                    assertEquals(Duration.ofMinutes(2), summary.totalWatchTime)
                    // today, yesterday (empty), 2 days ago, 3 days ago (empty); 4 days ago broke the limit.
                    assertEquals(4, summary.streakDays)
                    cancelAndIgnoreRemainingEvents()
                }
            }

        @Test
        fun `no history means no streak, and allowance and block-all goals apply`() =
            runTest {
                observe(3).test {
                    assertEquals(0, awaitItem().streakDays)
                    repository.put(DailyStats(today, shortsWatched = 1))
                    assertEquals(0, awaitItem().streakDays) // block all: any watched Short breaks it
                    policies.update {
                        BlockingPolicy(mode = BlockMode.TimeAllowance(allowance = Duration.ofMinutes(10)))
                    }
                    assertEquals(1, awaitItem().streakDays)
                    cancelAndIgnoreRemainingEvents()
                }
            }
    }
}
