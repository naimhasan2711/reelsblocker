package com.nakibul.hassan.reelsblocker.core.data.di

import com.nakibul.hassan.reelsblocker.blocker.engine.rules.RuleSetSource
import com.nakibul.hassan.reelsblocker.core.data.repository.DataStorePinRepository
import com.nakibul.hassan.reelsblocker.core.data.repository.DataStorePolicyRepository
import com.nakibul.hassan.reelsblocker.core.data.repository.DataStorePreferencesRepository
import com.nakibul.hassan.reelsblocker.core.data.repository.DataStoreUsageCounterRepository
import com.nakibul.hassan.reelsblocker.core.data.repository.RoomStatsRepository
import com.nakibul.hassan.reelsblocker.core.data.rules.FileRemoteRulesStore
import com.nakibul.hassan.reelsblocker.core.data.rules.RemoteRulesStore
import com.nakibul.hassan.reelsblocker.core.data.rules.UpdatableRuleSetSource
import com.nakibul.hassan.reelsblocker.core.data.time.BroadcastTimeChangeSignal
import com.nakibul.hassan.reelsblocker.core.domain.repository.PinRepository
import com.nakibul.hassan.reelsblocker.core.domain.repository.PolicyRepository
import com.nakibul.hassan.reelsblocker.core.domain.repository.PreferencesRepository
import com.nakibul.hassan.reelsblocker.core.domain.repository.RulesUpdateRepository
import com.nakibul.hassan.reelsblocker.core.domain.repository.StatsRepository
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
    fun ruleSetSource(impl: UpdatableRuleSetSource): RuleSetSource

    @Binds
    fun rulesUpdateRepository(impl: UpdatableRuleSetSource): RulesUpdateRepository

    @Binds
    fun remoteRulesStore(impl: FileRemoteRulesStore): RemoteRulesStore

    @Binds
    fun preferencesRepository(impl: DataStorePreferencesRepository): PreferencesRepository

    @Binds
    fun statsRepository(impl: RoomStatsRepository): StatsRepository

    @Binds
    fun pinRepository(impl: DataStorePinRepository): PinRepository
}
