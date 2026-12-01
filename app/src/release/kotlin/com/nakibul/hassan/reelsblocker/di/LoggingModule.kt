package com.nakibul.hassan.reelsblocker.di

import com.nakibul.hassan.reelsblocker.core.common.logging.AppLogger
import com.nakibul.hassan.reelsblocker.core.common.logging.NoOpLogger
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

/** Release builds never log (THREAT_MODEL I1). */
@Module
@InstallIn(SingletonComponent::class)
object LoggingModule {
    @Provides
    fun logger(): AppLogger = NoOpLogger
}
