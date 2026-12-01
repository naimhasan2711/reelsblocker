package com.nakibul.hassan.reelsblocker.di

import android.content.Context
import android.os.SystemClock
import android.provider.Settings
import com.nakibul.hassan.reelsblocker.BuildConfig
import com.nakibul.hassan.reelsblocker.core.common.dispatchers.ApplicationScope
import com.nakibul.hassan.reelsblocker.core.common.dispatchers.Dispatcher
import com.nakibul.hassan.reelsblocker.core.common.dispatchers.ReelsDispatcher
import com.nakibul.hassan.reelsblocker.core.common.telemetry.CrashReporter
import com.nakibul.hassan.reelsblocker.core.common.telemetry.HealthSignals
import com.nakibul.hassan.reelsblocker.core.common.telemetry.NoOpCrashReporter
import com.nakibul.hassan.reelsblocker.core.common.telemetry.NoOpHealthSignals
import com.nakibul.hassan.reelsblocker.core.common.time.TimeSource
import com.nakibul.hassan.reelsblocker.core.data.repository.AppVersionCode
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob

@Module
@InstallIn(SingletonComponent::class)
object CommonModule {
    @Provides
    @Dispatcher(ReelsDispatcher.Default)
    fun defaultDispatcher(): CoroutineDispatcher = Dispatchers.Default

    @Provides
    @Dispatcher(ReelsDispatcher.IO)
    fun ioDispatcher(): CoroutineDispatcher = Dispatchers.IO

    @OptIn(ExperimentalCoroutinesApi::class)
    @Provides
    @Singleton
    @Dispatcher(ReelsDispatcher.Evaluator)
    fun evaluatorDispatcher(): CoroutineDispatcher = Dispatchers.Default.limitedParallelism(1)

    @Provides
    @Singleton
    @ApplicationScope
    fun applicationScope(
        @Dispatcher(ReelsDispatcher.Default) dispatcher: CoroutineDispatcher
    ): CoroutineScope = CoroutineScope(SupervisorJob() + dispatcher)

    @Provides
    @Singleton
    fun timeSource(
        @ApplicationContext context: Context
    ): TimeSource = AndroidTimeSource(context)

    @Provides
    fun appVersionCode(): AppVersionCode = AppVersionCode(BuildConfig.VERSION_CODE)

    // Telemetry stays no-op until the opt-in Crashlytics binding lands in Phase 6 (ADR-009).
    @Provides
    fun crashReporter(): CrashReporter = NoOpCrashReporter

    @Provides
    fun healthSignals(): HealthSignals = NoOpHealthSignals
}

private class AndroidTimeSource(context: Context) : TimeSource {
    private val resolver = context.applicationContext.contentResolver

    override fun now(): Instant = Instant.now()

    override fun elapsedRealtime(): Duration = Duration.ofMillis(SystemClock.elapsedRealtime())

    override fun zone(): ZoneId = ZoneId.systemDefault()

    override fun bootCount(): Int = Settings.Global.getInt(resolver, Settings.Global.BOOT_COUNT, 0)

    override fun autoTimeEnabled(): Boolean = Settings.Global.getInt(resolver, Settings.Global.AUTO_TIME, 1) == 1
}
