package com.nakibul.hassan.reelsblocker.core.designsystem.component

import java.time.Duration
import org.junit.Assert.assertEquals
import org.junit.Test

class CountdownFormatTest {
    @Test
    fun formatsMinutesHoursAndNegatives() {
        assertEquals("0:00", formatCountdown(Duration.ofSeconds(-5)))
        assertEquals("4:07", formatCountdown(Duration.ofSeconds(247)))
        assertEquals("1:05:09", formatCountdown(Duration.ofSeconds(3_909)))
    }
}
