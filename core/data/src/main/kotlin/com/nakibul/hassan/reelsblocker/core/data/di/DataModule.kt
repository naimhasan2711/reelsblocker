package com.nakibul.hassan.reelsblocker.core.data.di

import com.nakibul.hassan.reelsblocker.blocker.engine.rules.RuleSetSource
import com.nakibul.hassan.reelsblocker.core.data.repository.BundledRuleSetSource
import com.nakibul.hassan.reelsblocker.core.data.repository.DataStorePolicyRepository
import com.nakibul.hassan.reelsblocker.core.data.repository.DataStoreUsageCounterRepository
import com.nakibul.hassan.reelsblocker.core.data.time.BroadcastTimeChangeSignal
import com.nakibul.hassan.reelsblocker.core.domain.repository.PolicyRepository
import com.nakibul.hassan.reelsblocker.core.domain.repository.TimeChangeSignal
import com.nakibul.hassan.reelsblocker.core.domain.repository.UsageCounterRepository
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@Module
@InstallIn(SingletonComponent::class)
interface DataModule {
    @Binds
    fun policyRepository(impl: DataStorePolicyRepository): PolicyRepository

    @Binds
    fun usageCounterRepository(impl: DataStoreUsageCounterRepository): UsageCounterRepository

    @Binds
    fun timeChangeSignal(impl: BroadcastTimeChangeSignal): TimeChangeSignal

    @Binds
    fun ruleSetSource(impl: BundledRuleSetSource): RuleSetSource
}
