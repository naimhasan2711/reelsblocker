package com.nakibul.hassan.reelsblocker.core.domain.usecase

import com.nakibul.hassan.reelsblocker.core.common.result.Outcome
import com.nakibul.hassan.reelsblocker.core.domain.protection.ProtectionDecision
import com.nakibul.hassan.reelsblocker.core.domain.protection.ProtectionGuard
import com.nakibul.hassan.reelsblocker.core.domain.repository.PolicyRepository
import com.nakibul.hassan.reelsblocker.core.domain.time.TrustedClock
import com.nakibul.hassan.reelsblocker.core.model.BlockMode
import com.nakibul.hassan.reelsblocker.core.model.ShortsPlatform
import java.time.Duration
import javax.inject.Inject
import kotlinx.coroutines.flow.first

/** Turns protection on, optionally after an activation delay (F1, F2). Never needs authentication. */
class TurnProtectionOnUseCase
@Inject
constructor(
    private val policies: PolicyRepository,
    private val clock: TrustedClock
) {
    suspend operator fun invoke(delay: Duration) {
        require(!delay.isNegative) { "delay must not be negative" }
        require(delay <= MAX_DELAY) { "delay must be at most $MAX_DELAY" }
        policies.update { policy ->
            policy.copy(
                enabled = true,
                activation = if (delay.isZero) null else clock.deadlineAfter(delay)
            )
        }
    }

    companion object {
        val MAX_DELAY: Duration = Duration.ofHours(24)
    }
}

/** Turns protection off, subject to PIN/biometric and commitment lock (F10, acceptance criterion 6). */
class TurnProtectionOffUseCase
@Inject
constructor(
    private val policies: PolicyRepository,
    private val guard: ProtectionGuard
) {
    suspend operator fun invoke(authenticated: Boolean): Outcome<Unit, ProtectionDecision> {
        val decision = guard.canRelax(policies.policy.first(), authenticated)
        if (decision != ProtectionDecision.Allowed) return Outcome.Failure(decision)
        policies.update { it.copy(enabled = false, activation = null) }
        return Outcome.Success(Unit)
    }
}

/**
 * Switches an app's blocking mode (F17, ADR-053); null [platform] sets every app (onboarding). Changing
 * it while protection is on counts as relaxing.
 */
class SetBlockModeUseCase
@Inject
constructor(
    private val policies: PolicyRepository,
    private val guard: ProtectionGuard
) {
    suspend operator fun invoke(
        mode: BlockMode,
        authenticated: Boolean,
        platform: ShortsPlatform? = ShortsPlatform.YouTube
    ): Outcome<Unit, ProtectionDecision> {
        val policy = policies.policy.first()
        if (policy.enabled) {
            val decision = guard.canRelax(policy, authenticated)
            if (decision != ProtectionDecision.Allowed) return Outcome.Failure(decision)
        }
        policies.update { current ->
            if (platform == null) {
                current.copy(mode = mode, instagramMode = mode, facebookMode = mode, tiktokMode = mode)
            } else {
                current.withMode(platform, mode)
            }
        }
        return Outcome.Success(Unit)
    }
}

/**
 * Turns blocking on or off for one app (ADR-052). Adding an app only strengthens protection, so it is
 * always allowed; removing one while protection is on counts as relaxing (PIN, commitment lock). The
 * last blocked app can't be removed (the master switch turns blocking off): that request is a no-op.
 */
class SetPlatformBlockedUseCase
@Inject
constructor(
    private val policies: PolicyRepository,
    private val guard: ProtectionGuard
) {
    suspend operator fun invoke(
        platform: ShortsPlatform,
        blocked: Boolean,
        authenticated: Boolean
    ): Outcome<Unit, ProtectionDecision> {
        val policy = policies.policy.first()
        val relaxes = !blocked && platform in policy.platforms && policy.platforms != setOf(platform)
        val guarded = relaxes && policy.enabled
        val decision = if (guarded) guard.canRelax(policy, authenticated) else ProtectionDecision.Allowed
        if (decision != ProtectionDecision.Allowed) return Outcome.Failure(decision)
        policies.update { current ->
            val next = if (blocked) current.platforms + platform else current.platforms - platform
            if (next.isEmpty()) current else current.copy(platforms = next)
        }
        return Outcome.Success(Unit)
    }
}
