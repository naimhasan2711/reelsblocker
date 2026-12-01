package com.nakibul.hassan.reelsblocker.core.data.repository

import com.nakibul.hassan.reelsblocker.blocker.engine.rules.BundledRules
import com.nakibul.hassan.reelsblocker.blocker.engine.rules.DetectionRuleSet
import com.nakibul.hassan.reelsblocker.blocker.engine.rules.RuleSetSource
import com.nakibul.hassan.reelsblocker.core.datastore.CounterLocalDataSource
import com.nakibul.hassan.reelsblocker.core.datastore.PolicyLocalDataSource
import com.nakibul.hassan.reelsblocker.core.domain.repository.PolicyRepository
import com.nakibul.hassan.reelsblocker.core.domain.repository.UsageCounterRepository
import com.nakibul.hassan.reelsblocker.core.model.BlockingPolicy
import com.nakibul.hassan.reelsblocker.core.model.UsageCounter
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

@Singleton
class DataStorePolicyRepository
@Inject
constructor(private val local: PolicyLocalDataSource) : PolicyRepository {
    override val policy: Flow<BlockingPolicy> = local.policy

    override suspend fun update(transform: (BlockingPolicy) -> BlockingPolicy): BlockingPolicy = local.update(
        transform
    )
}

@Singleton
class DataStoreUsageCounterRepository
@Inject
constructor(private val local: CounterLocalDataSource) :
    UsageCounterRepository {
    override val counter: Flow<UsageCounter?> = local.counter

    override suspend fun update(transform: (UsageCounter?) -> UsageCounter): UsageCounter = local.update(transform)
}

/**
 * Rules shipped in the app. Phase 4 verifies their Ed25519 signature; Phase 6 adds signed remote
 * updates that replace this value atomically (brief §5.4).
 */
@Singleton
class BundledRuleSetSource
@Inject
constructor(appVersion: AppVersionCode) : RuleSetSource {
    private val state = MutableStateFlow<DetectionRuleSet>(BundledRules.load(appVersion.value))
    override val rules: StateFlow<DetectionRuleSet> = state.asStateFlow()
}

/** The running app's versionCode, for rule compatibility checks. Provided by `:app`. */

data class AppVersionCode(val value: Int)
