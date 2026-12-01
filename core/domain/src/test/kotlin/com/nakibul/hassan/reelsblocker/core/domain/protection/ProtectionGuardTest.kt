package com.nakibul.hassan.reelsblocker.core.domain.protection

import com.nakibul.hassan.reelsblocker.core.common.result.Outcome
import com.nakibul.hassan.reelsblocker.core.domain.time.TrustedClock
import com.nakibul.hassan.reelsblocker.core.model.BlockingPolicy
import com.nakibul.hassan.reelsblocker.core.model.LockSettings
import com.nakibul.hassan.reelsblocker.core.model.UsageCounter
import com.nakibul.hassan.reelsblocker.core.testing.FakeTimeSource
import java.time.Duration
import java.time.LocalDate
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class ProtectionGuardTest {
    private val time = FakeTimeSource()
    private val clock = TrustedClock(time)
    private val guard = ProtectionGuard(clock)
    private val day = LocalDate.of(2026, 1, 5)

    @Test
    fun `relaxing is allowed without a lock`() {
        assertEquals(ProtectionDecision.Allowed, guard.canRelax(BlockingPolicy(enabled = true), authenticated = false))
    }

    @Test
    fun `PIN lock requires authentication`() {
        val policy = BlockingPolicy(enabled = true, lock = LockSettings(authRequired = true))
        assertEquals(ProtectionDecision.NeedsAuthentication, guard.canRelax(policy, authenticated = false))
        assertEquals(ProtectionDecision.Allowed, guard.canRelax(policy, authenticated = true))
    }

    @Test
    fun `commitment lock denies even an authenticated user until it ends`() {
        val commitment = clock.deadlineAfter(Duration.ofHours(2))
        val policy = BlockingPolicy(enabled = true, lock = LockSettings(authRequired = true, commitment = commitment))
        assertEquals(
            ProtectionDecision.DeniedByCommitment(Duration.ofHours(2)),
            guard.canRelax(policy, authenticated = true)
        )
        time.setWallClock(time.now().plus(Duration.ofDays(1))) // clock tricks don't help
        assertTrue(guard.canRelax(policy, authenticated = true) is ProtectionDecision.DeniedByCommitment)
        time.advance(Duration.ofHours(2))
        assertEquals(ProtectionDecision.Allowed, guard.canRelax(policy, authenticated = true))
        assertNull(guard.commitmentRemaining(policy))
    }

    @Test
    fun `emergency unlock clears the lock and is budgeted per period`() {
        val policy = BlockingPolicy(enabled = true, lock = LockSettings(emergencyUnlocksPerPeriod = 1))
        val locked = UsageCounter(period = day, shortsCount = 10, lock = clock.deadlineAfter(Duration.ofHours(3)))

        val first = guard.emergencyUnlock(policy, locked) as Outcome.Success
        assertNull(first.value.lock)
        assertEquals(0, first.value.shortsCount)
        assertEquals(1, first.value.emergencyUnlocks)

        val relocked = first.value.copy(lock = clock.deadlineAfter(Duration.ofHours(1)))
        assertEquals(Outcome.Failure(EmergencyUnlockDenied.PeriodLimitReached), guard.emergencyUnlock(policy, relocked))
    }

    @Test
    fun `emergency unlock needs an active lock and no commitment`() {
        val policy = BlockingPolicy(enabled = true)
        assertEquals(
            Outcome.Failure(EmergencyUnlockDenied.NotLocked),
            guard.emergencyUnlock(policy, UsageCounter(period = day))
        )
        val expired = UsageCounter(period = day, lock = clock.deadlineAfter(Duration.ZERO))
        assertEquals(Outcome.Failure(EmergencyUnlockDenied.NotLocked), guard.emergencyUnlock(policy, expired))

        val committed = policy.copy(lock = LockSettings(commitment = clock.deadlineAfter(Duration.ofMinutes(5))))
        val locked = UsageCounter(period = day, lock = clock.deadlineAfter(Duration.ofHours(1)))
        assertEquals(
            Outcome.Failure(EmergencyUnlockDenied.CommitmentActive(Duration.ofMinutes(5))),
            guard.emergencyUnlock(committed, locked)
        )
    }

    @Test
    fun `commitment duration is bounded so nobody is trapped`() {
        assertTrue(guard.commitmentFor(Duration.ofDays(7)) is Outcome.Success)
        assertEquals(Outcome.Failure(InvalidCommitmentDuration), guard.commitmentFor(Duration.ofDays(31)))
        assertEquals(Outcome.Failure(InvalidCommitmentDuration), guard.commitmentFor(Duration.ZERO))
        assertEquals(Outcome.Failure(InvalidCommitmentDuration), guard.commitmentFor(Duration.ofMinutes(-1)))
    }

    @Test
    fun `lock settings validate the emergency budget`() {
        assertThrows(IllegalArgumentException::class.java) { LockSettings(emergencyUnlocksPerPeriod = 11) }
    }
}
