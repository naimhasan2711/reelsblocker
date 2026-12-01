package com.nakibul.hassan.reelsblocker.core.domain.usecase

import com.nakibul.hassan.reelsblocker.core.domain.repository.PolicyRepository
import com.nakibul.hassan.reelsblocker.core.domain.repository.ProtectionHealthRepository
import com.nakibul.hassan.reelsblocker.core.model.BlockingPolicy
import com.nakibul.hassan.reelsblocker.core.model.ProtectionHealth
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

/** The user's settings, for screens that edit them. */
class ObservePolicyUseCase
@Inject
constructor(private val policies: PolicyRepository) {
    operator fun invoke(): Flow<BlockingPolicy> = policies.policy
}

/** Service health for the home screen (F6). */
class ObserveProtectionHealthUseCase
@Inject
constructor(private val health: ProtectionHealthRepository) {
    operator fun invoke(): StateFlow<ProtectionHealth> = health.health

    fun refresh() = health.refresh()
}
