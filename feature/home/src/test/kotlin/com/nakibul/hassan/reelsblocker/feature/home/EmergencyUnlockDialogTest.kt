package com.nakibul.hassan.reelsblocker.feature.home

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nakibul.hassan.reelsblocker.core.designsystem.theme.ReelsTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [36])
class EmergencyUnlockDialogTest {
    @get:Rule
    val compose = createComposeRule()

    private val events = mutableListOf<HomeEvent>()

    @Test
    fun unlockNeedsTheExactPhrase() {
        compose.setContent { ReelsTheme { EmergencyUnlockDialog(waitSeconds = 0, onEvent = { events += it }) } }
        compose.onNodeWithText("Unlock early?").assertIsDisplayed()
        compose.onNodeWithText("Unlock").assertIsNotEnabled()
        compose.onNode(hasSetTextAction()).performTextInput("I choose to watch now")
        compose.onNodeWithText("Unlock").assertIsEnabled().performClick()
        compose.onNodeWithText("Cancel").performClick()
        assertTrue(HomeEvent.ConfirmEmergency in events)
        assertTrue(HomeEvent.ShowEmergency(false) in events)
    }
}
