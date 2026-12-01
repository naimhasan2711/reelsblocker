package com.nakibul.hassan.reelsblocker.core.database.di

import android.content.Context
import androidx.room.Room
import com.nakibul.hassan.reelsblocker.core.database.DailyStatsDao
import com.nakibul.hassan.reelsblocker.core.database.StatsDatabase
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {
    @Provides
    @Singleton
    fun statsDatabase(
        @ApplicationContext context: Context
    ): StatsDatabase = Room.databaseBuilder(context, StatsDatabase::class.java, StatsDatabase.NAME).build()

    @Provides
    fun dailyStatsDao(database: StatsDatabase): DailyStatsDao = database.dailyStats()
}
