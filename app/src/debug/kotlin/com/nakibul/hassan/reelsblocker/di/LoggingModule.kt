package com.nakibul.hassan.reelsblocker.di

import android.util.Log
import com.nakibul.hassan.reelsblocker.core.common.logging.AppLogger
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

/**
 * Debug-only Logcat logger. This source set is not compiled into release builds. `debug` uses the
 * warning level because some OEM builds (e.g. Vivo) drop D/I app logs, which hides device traces.
 */
@Module
@InstallIn(SingletonComponent::class)
object LoggingModule {
    @Provides
    fun logger(): AppLogger = LogcatLogger
}

private object LogcatLogger : AppLogger {
    override fun debug(
        tag: String,
        message: () -> String
    ) {
        Log.w(tag, message())
    }

    override fun warn(
        tag: String,
        throwable: Throwable?,
        message: () -> String
    ) {
        Log.w(tag, message(), throwable)
    }

    override fun error(
        tag: String,
        throwable: Throwable?,
        message: () -> String
    ) {
        Log.e(tag, message(), throwable)
    }
}
