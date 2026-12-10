package com.nakibul.hassan.reelsblocker.blocker.service.overlay

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nakibul.hassan.reelsblocker.core.designsystem.theme.ReelsTheme
import java.time.Duration
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class BlockedOverlayContentTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun showsCountdownAndClosesOnRequest() {
        var closed = 0
        // The overlay ticks once a second forever; drive the clock by hand so the test stays idle-able.
        compose.mainClock.autoAdvance = false
        compose.setContent {
            ReelsTheme {
                BlockedOverlayContent(lockInfo = {
                    LockInfo(Duration.ofMinutes(83), lockAllYouTube = false)
                }, onClose = { closed++ })
            }
        }
        compose.mainClock.advanceTimeByFrame()
        compose.onNodeWithText("1:23:00").assertIsDisplayed()
        compose.onNodeWithText(
            "Shorts are paused until your lock ends. The rest of YouTube still works",
            substring = true
        ).assertIsDisplayed()
        compose.onNodeWithText("OK, got it").performClick()
        assertEquals(1, closed)
    }

    @Test
    fun namesTheAppThatWasClosed() {
        compose.mainClock.autoAdvance = false
        compose.setContent {
            ReelsTheme {
                BlockedOverlayContent(
                    lockInfo = { LockInfo(Duration.ofMinutes(20), lockAllYouTube = false) },
                    onClose = {},
                    platform = com.nakibul.hassan.reelsblocker.core.model.ShortsPlatform.Instagram
                )
            }
        }
        compose.mainClock.advanceTimeByFrame()
        compose.onNodeWithText("Nice! You've used your Reels for now").assertIsDisplayed()
        compose.onNodeWithText("The rest of Instagram still works", substring = true).assertIsDisplayed()
    }
}
