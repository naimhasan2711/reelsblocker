package com.nakibul.hassan.reelsblocker.core.designsystem.component

import java.time.Duration
import java.util.Locale

/** `1:05:09` or `4:07`, shared by every timer so they all read the same. Negative shows `0:00`. */
fun formatCountdown(duration: Duration): String {
    val total = duration.seconds.coerceAtLeast(0)
    val hours = total / SECONDS_PER_HOUR
    val minutes = (total % SECONDS_PER_HOUR) / SECONDS_PER_MINUTE
    val seconds = total % SECONDS_PER_MINUTE
    return if (hours > 0) {
        String.format(Locale.ROOT, "%d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format(Locale.ROOT, "%d:%02d", minutes, seconds)
    }
}

private const val SECONDS_PER_MINUTE = 60L
private const val SECONDS_PER_HOUR = 3_600L
