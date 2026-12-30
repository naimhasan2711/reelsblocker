package com.nakibul.hassan.reelsblocker.feature.home

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nakibul.hassan.reelsblocker.core.designsystem.theme.ReelsTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
        compose.onNodeWithText("Hold to unlock").assertIsNotEnabled()
        compose.onNode(hasSetTextAction()).performTextInput("I choose to watch now")
        // A tap isn't enough; holding is.
        compose.onNodeWithText("Hold to unlock").assertIsEnabled().performClick()
        compose.waitForIdle()
        assertFalse(HomeEvent.ConfirmEmergency in events)
        compose.onNodeWithText("Hold to unlock").performTouchInput { longClick(durationMillis = 1_500) }
        compose.waitForIdle()
        assertEquals(1, events.count { it == HomeEvent.ConfirmEmergency })
        compose.onNodeWithText("Cancel").performClick()
        assertTrue(HomeEvent.ShowEmergency(false) in events)
    }

    /** TalkBack can't hold: its double-tap runs the click action, which confirms straight away. */
    @Test
    fun screenReadersConfirmWithoutHolding() {
        compose.setContent { ReelsTheme { EmergencyUnlockDialog(waitSeconds = 0, onEvent = { events += it }) } }
        compose.onNode(hasSetTextAction()).performTextInput("I choose to watch now")
        compose.onNodeWithText("Hold to unlock").performSemanticsAction(SemanticsActions.OnClick)
        assertTrue(HomeEvent.ConfirmEmergency in events)
    }
}
