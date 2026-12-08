package com.nakibul.hassan.reelsblocker.core.domain.protection

import com.nakibul.hassan.reelsblocker.core.common.result.Outcome
import com.nakibul.hassan.reelsblocker.core.domain.time.TrustedClock
import com.nakibul.hassan.reelsblocker.core.model.BlockingPolicy
import com.nakibul.hassan.reelsblocker.core.model.LockSettings
import com.nakibul.hassan.reelsblocker.core.model.PlatformUsage
import com.nakibul.hassan.reelsblocker.core.model.TrustedDeadline
import com.nakibul.hassan.reelsblocker.core.model.UsageCounter
import java.time.Duration
import javax.inject.Inject

/** Whether a protection-weakening action (turning off, relaxing settings) may proceed (F10). */
sealed interface ProtectionDecision {
    data object Allowed : ProtectionDecision

    data object NeedsAuthentication : ProtectionDecision

    data class DeniedByCommitment(val remaining: Duration) : ProtectionDecision
}

sealed interface EmergencyUnlockDenied {
    data object NotLocked : EmergencyUnlockDenied

    data class CommitmentActive(val remaining: Duration) : EmergencyUnlockDenied

    data object PeriodLimitReached : EmergencyUnlockDenied

    /** A child's phone with a PIN: the parent must enter it (ADR-055). */
    data object NeedsPin : EmergencyUnlockDenied
}

data object InvalidCommitmentDuration

/** Self-control rules: PIN/biometric gate, commitment lock and emergency unlock budget (F10, F23). */
class ProtectionGuard
@Inject
constructor(private val clock: TrustedClock) {
    fun canRelax(
        policy: BlockingPolicy,
        authenticated: Boolean
    ): ProtectionDecision {
        commitmentRemaining(policy)?.let { return ProtectionDecision.DeniedByCommitment(it) }
        return if (policy.lock.authRequired && !authenticated) {
            ProtectionDecision.NeedsAuthentication
        } else {
            ProtectionDecision.Allowed
        }
    }

    /**
     * Clears an active limit lock and resets the counter. The caller must already have applied
     * the friction step (wait + typed sentence) or PIN check; this enforces the hard rules.
     */
    fun emergencyUnlock(
        policy: BlockingPolicy,
        counter: UsageCounter,
        authenticated: Boolean = true
    ): Outcome<UsageCounter, EmergencyUnlockDenied> {
        val commitment = commitmentRemaining(policy)
        val youtubeLocked = counter.lock?.let { !clock.isExpired(it) } == true
        val instagramLocked = counter.instagram.lock?.let { !clock.isExpired(it) } == true
        val facebookLocked = counter.facebook.lock?.let { !clock.isExpired(it) } == true
        val tiktokLocked = counter.tiktok.lock?.let { !clock.isExpired(it) } == true
        return when {
            commitment != null -> Outcome.Failure(EmergencyUnlockDenied.CommitmentActive(commitment))

            !youtubeLocked && !instagramLocked && !facebookLocked && !tiktokLocked -> Outcome.Failure(
                EmergencyUnlockDenied.NotLocked
            )

            counter.emergencyUnlocks >= policy.lock.emergencyUnlocksPerPeriod ->
                Outcome.Failure(EmergencyUnlockDenied.PeriodLimitReached)

            policy.lock.unlockNeedsPin && !authenticated -> Outcome.Failure(EmergencyUnlockDenied.NeedsPin)

            // One unlock clears every app's lock (ADR-053) and resets the locked apps' counts.
            else -> {
                val youtube = if (youtubeLocked) {
                    counter.copy(
                        lock = null,
                        shortsCount = 0,
                        watchTime = Duration.ZERO
                    )
                } else {
                    counter
                }
                val unlocked =
                    youtube.copy(
                        instagram = if (instagramLocked) PlatformUsage() else youtube.instagram,
                        facebook = if (facebookLocked) PlatformUsage() else youtube.facebook,
                        tiktok = if (tiktokLocked) PlatformUsage() else youtube.tiktok
                    )
                Outcome.Success(unlocked.copy(emergencyUnlocks = counter.emergencyUnlocks + 1))
            }
        }
    }

    /** A commitment lock deadline; always time-limited so nobody is trapped (brief §4.2). */
    fun commitmentFor(duration: Duration): Outcome<TrustedDeadline, InvalidCommitmentDuration> =
        if (duration.isNegative || duration.isZero || duration > LockSettings.MAX_COMMITMENT) {
            Outcome.Failure(InvalidCommitmentDuration)
        } else {
            Outcome.Success(clock.deadlineAfter(duration))
        }

    fun commitmentRemaining(policy: BlockingPolicy): Duration? =
        policy.lock.commitment
            ?.let(clock::remaining)
            ?.takeUnless { it.isZero }
}
