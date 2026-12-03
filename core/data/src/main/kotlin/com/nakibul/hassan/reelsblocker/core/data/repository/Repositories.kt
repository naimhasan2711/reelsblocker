package com.nakibul.hassan.reelsblocker.core.data.repository

import com.nakibul.hassan.reelsblocker.core.datastore.CounterLocalDataSource
import com.nakibul.hassan.reelsblocker.core.datastore.PolicyLocalDataSource
import com.nakibul.hassan.reelsblocker.core.domain.repository.PolicyRepository
import com.nakibul.hassan.reelsblocker.core.domain.repository.UsageCounterRepository
import com.nakibul.hassan.reelsblocker.core.model.BlockingPolicy
import com.nakibul.hassan.reelsblocker.core.model.UsageCounter
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow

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

/** The running app's versionCode, for rule compatibility checks. Provided by `:app`. */

data class AppVersionCode(val value: Int)
