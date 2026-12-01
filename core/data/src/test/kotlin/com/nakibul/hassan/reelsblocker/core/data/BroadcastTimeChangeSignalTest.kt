package com.nakibul.hassan.reelsblocker.core.data

import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.cash.turbine.test
import com.nakibul.hassan.reelsblocker.core.data.time.BroadcastTimeChangeSignal
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
@Config(sdk = [36])
class BroadcastTimeChangeSignalTest {
    @Test
    fun clockAndZoneBroadcastsEmit() =
        runTest(UnconfinedTestDispatcher()) {
            val context = ApplicationProvider.getApplicationContext<android.content.Context>()
            val signal = BroadcastTimeChangeSignal(context, backgroundScope)
            signal.changes.test {
                context.sendBroadcast(Intent(Intent.ACTION_TIME_CHANGED))
                shadowOf(android.os.Looper.getMainLooper()).idle()
                awaitItem()
                context.sendBroadcast(Intent(Intent.ACTION_TIMEZONE_CHANGED))
                shadowOf(android.os.Looper.getMainLooper()).idle()
                awaitItem()
                context.sendBroadcast(Intent(Intent.ACTION_SCREEN_ON))
                shadowOf(android.os.Looper.getMainLooper()).idle()
                expectNoEvents()
                cancelAndIgnoreRemainingEvents()
            }
        }
}
