package com.nakibul.hassan.reelsblocker.core.ui

import android.os.SystemClock
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import java.time.Duration
import kotlinx.coroutines.delay

/**
 * Ticks [remaining] down once per second on screen. The source of truth stays in the domain
 * (trusted deadlines); this only animates the display between state updates.
 */
@Composable
fun rememberCountdown(remaining: Duration): Duration {
    var shown by remember(remaining) { mutableStateOf(remaining) }
    LaunchedEffect(remaining) {
        val start = SystemClock.elapsedRealtime()
        while (!shown.isZero) {
            delay(TICK_MS)
            val left = remaining.minusMillis(SystemClock.elapsedRealtime() - start)
            shown = if (left.isNegative) Duration.ZERO else left
        }
    }
    return shown
}

private const val TICK_MS = 1_000L
