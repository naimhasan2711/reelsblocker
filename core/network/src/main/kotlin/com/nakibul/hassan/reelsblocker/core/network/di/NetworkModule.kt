package com.nakibul.hassan.reelsblocker.core.network.di

import com.nakibul.hassan.reelsblocker.core.network.HttpsRulesFetcher
import com.nakibul.hassan.reelsblocker.core.network.RemoteRulesFetcher
import com.nakibul.hassan.reelsblocker.core.network.RulesPublicKeys
import com.nakibul.hassan.reelsblocker.core.network.RulesSignatureVerifier
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@Module
@InstallIn(SingletonComponent::class)
interface NetworkModule {
    @Binds
    fun remoteRulesFetcher(impl: HttpsRulesFetcher): RemoteRulesFetcher

    companion object {
        @Provides
        fun rulesSignatureVerifier(): RulesSignatureVerifier = RulesSignatureVerifier(RulesPublicKeys.all)
    }
}
