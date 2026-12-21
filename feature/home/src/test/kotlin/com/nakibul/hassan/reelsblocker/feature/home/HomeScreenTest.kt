package com.nakibul.hassan.reelsblocker.feature.home

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nakibul.hassan.reelsblocker.core.designsystem.theme.ReelsTheme
import com.nakibul.hassan.reelsblocker.core.model.BlockMode
import com.nakibul.hassan.reelsblocker.core.model.BlockingPolicy
import com.nakibul.hassan.reelsblocker.core.model.BlockingState
import com.nakibul.hassan.reelsblocker.core.model.LimitAction
import com.nakibul.hassan.reelsblocker.core.model.PinPromptState
import com.nakibul.hassan.reelsblocker.core.model.ProtectionHealth
import com.nakibul.hassan.reelsblocker.core.model.ShortsPlatform
import java.time.Duration
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class HomeScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private val events = mutableListOf<HomeEvent>()

    private fun show(state: HomeUiState) =
        compose.setContent { ReelsTheme { HomeScreen(state = state, onEvent = { events += it }) } }

    @Test
    fun disabledServiceShowsFixAndDisclosure() {
        show(HomeUiState(loading = false, health = ProtectionHealth(serviceEnabled = false)))
        compose.onNodeWithText("Protection is off", substring = true).assertIsDisplayed()
        compose.onNodeWithText("Fix").performClick()
        assertTrue(HomeEvent.FixProtection in events)
    }

    @Test
    fun disclosureButtonsSendEvents() {
        show(HomeUiState(loading = false, showDisclosure = true))
        compose.onNodeWithText("Agree & continue").performClick()
        compose.onNodeWithText("Not now").performClick()
        assertTrue(HomeEvent.DisclosureAccepted in events)
        assertTrue(HomeEvent.DisclosureDismissed in events)
    }

    @Test
    fun offStateOffersDelaysAndModes() {
        show(HomeUiState(loading = false, health = ProtectionHealth(serviceEnabled = true, serviceRunning = true)))
        compose.onNodeWithText("Protection is running").assertIsDisplayed()
        compose.onNodeWithText("15 min").performClick()
        compose.onNodeWithText("2 hours").performClick()
        compose.onAllNodesWithText("Daily count")[0].performScrollTo().performClick()
        assertTrue(HomeEvent.SelectDelay(15) in events)
        assertTrue(HomeEvent.SelectDelay(120) in events)
        assertTrue(HomeEvent.SelectMode(ModeKind.Limit, ShortsPlatform.YouTube) in events)
    }

    @Test
    fun limitModeShowsProgressAndControls() {
        show(
            HomeUiState(
                loading = false,
                state =
                    BlockingState.Active.Counting(
                        7,
                        10,
                        Duration.ZERO,
                        LimitAction.LockAllYouTube,
                        lockOnNextShort = false,
                        lockOnNextCount = false,
                        warning = true
                    ),
                policy = BlockingPolicy(enabled = true, mode = BlockMode.ShortsLimit()),
                health = ProtectionHealth(serviceEnabled = true, serviceRunning = true, detectionNeedsUpdate = true)
            )
        )
        // Both apps are blocked, so the hero says which app it counts.
        compose.onNodeWithText("YouTube: 7 / 10 watched").assertIsDisplayed()
        compose.onNodeWithText("may have changed", substring = true).assertIsDisplayed()
        compose.onNodeWithText("3 left").assertIsDisplayed()
        compose.onNodeWithContentDescription("Increase").performScrollTo().performClick()
        compose.onNodeWithText("Pause all of YouTube at the limit").performScrollTo()
            .performSemanticsAction(SemanticsActions.OnClick)
        assertTrue(HomeEvent.ChangeLimit(1, ShortsPlatform.YouTube) in events)
        assertTrue(HomeEvent.SetLimitAction(LimitAction.BlockShortsOnly) in events)
    }

    @Test
    fun otherStatesRenderTheirStatus() {
        show(
            HomeUiState(
                loading = false,
                state = BlockingState.LockedOut(Duration.ofMinutes(5), LimitAction.LockAllYouTube),
                policy = BlockingPolicy(enabled = true, mode = BlockMode.TimeAllowance()),
                health = ProtectionHealth(serviceEnabled = true, serviceRunning = false)
            )
        )
        // Service not running: the hero says so instead of claiming a lock is enforced.
        compose.onNodeWithText("Not blocking right now").assertIsDisplayed()
        compose.onNodeWithText("not running", substring = true).assertIsDisplayed()
        compose.onNodeWithText("15 minutes a day").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun loadingShowsNoControls() {
        show(HomeUiState(loading = true))
        compose.onNodeWithText("Block Shorts & Reels").assertDoesNotExist()
    }

    @Test
    fun pendingAllowanceAndBlockAllHeroes() {
        var state by mutableStateOf(HomeUiState(loading = false, state = BlockingState.Pending(Duration.ofMinutes(15))))
        compose.setContent { ReelsTheme { HomeScreen(state = state, onEvent = { events += it }) } }
        compose.onNodeWithText("Starting soon").assertIsDisplayed()
        state =
            HomeUiState(
                loading = false,
                state = BlockingState.Active.Allowance(Duration.ofMinutes(5), Duration.ofMinutes(15), warning = true),
                policy = BlockingPolicy(enabled = true, mode = BlockMode.TimeAllowance()),
                health = ProtectionHealth(serviceEnabled = true, serviceRunning = true)
            )
        compose.onNodeWithText("Watch time").assertIsDisplayed()
        compose.onNodeWithContentDescription("Decrease").performScrollTo().performClick()
        assertTrue(HomeEvent.ChangeAllowance(-5, ShortsPlatform.YouTube) in events)
        state =
            HomeUiState(
                loading = false,
                state = BlockingState.Active.AllShorts,
                policy = BlockingPolicy(enabled = true),
                health = ProtectionHealth(serviceEnabled = true, serviceRunning = true)
            )
        // Both apps block everything: the hero speaks for both.
        compose.onNodeWithText("Shorts & Reels are blocked").assertIsDisplayed()
        // Tapping the label does nothing: only the switch takes taps.
        compose.onNodeWithText("Block Shorts & Reels", useUnmergedTree = true).performClick()
        assertTrue(events.none { it is HomeEvent.SetEnabled })
        compose.onNodeWithText("Block Shorts & Reels").performSemanticsAction(SemanticsActions.OnClick)
        assertTrue(HomeEvent.SetEnabled(false) in events)
    }

    @Test
    fun eachAppHasItsOwnCardWithItsOwnLimit() {
        show(
            HomeUiState(
                loading = false,
                state = BlockingState.Active.AllShorts,
                policy =
                    BlockingPolicy(
                        enabled = true,
                        mode = BlockMode.ShortsLimit(),
                        instagramMode = BlockMode.ShortsLimit()
                    ),
                health = ProtectionHealth(serviceEnabled = true, serviceRunning = true)
            )
        )
        // Each card has its own "How strict" picker and limit.
        assertEquals(4, compose.onAllNodesWithText("How strict").fetchSemanticsNodes().size)
        compose.onAllNodesWithContentDescription("Increase")[1].performScrollTo().performClick()
        assertTrue(HomeEvent.ChangeLimit(1, ShortsPlatform.Instagram) in events)
        compose.onAllNodesWithText("Block all")[1].performScrollTo().performClick()
        assertTrue(HomeEvent.SelectMode(ModeKind.AllShorts, ShortsPlatform.Instagram) in events)
        // Instagram is never locked as a whole: only YouTube's card offers it.
        assertEquals(1, compose.onAllNodesWithText("Pause all of YouTube at the limit").fetchSemanticsNodes().size)
    }

    @Test
    fun appsCanBeSwitchedSeparatelyButTheLastStaysOn() {
        var state by mutableStateOf(
            HomeUiState(
                loading = false,
                state = BlockingState.Active.AllShorts,
                policy = BlockingPolicy(enabled = true),
                health = ProtectionHealth(serviceEnabled = true, serviceRunning = true)
            )
        )
        compose.setContent { ReelsTheme { HomeScreen(state = state, onEvent = { events += it }) } }
        compose.onNodeWithText("Instagram Reels").performScrollTo()
            .performSemanticsAction(SemanticsActions.OnClick)
        assertTrue(HomeEvent.SetPlatform(ShortsPlatform.Instagram, blocked = false) in events)
        state = state.copy(policy = BlockingPolicy(enabled = true, platforms = setOf(ShortsPlatform.YouTube)))
        compose.onNodeWithText("YouTube Shorts are blocked").assertIsDisplayed()
        compose.onNodeWithText("At least one stays on", substring = true).performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("YouTube Shorts").performScrollTo().assertIsNotEnabled()
        compose.onNodeWithText("Instagram Reels").performSemanticsAction(SemanticsActions.OnClick)
        assertTrue(HomeEvent.SetPlatform(ShortsPlatform.Instagram, blocked = true) in events)
    }

    @Test
    fun youTubeCardOpensBlockedChannelsWithItsCount() {
        var opened = 0
        compose.setContent {
            ReelsTheme {
                HomeScreen(
                    state =
                        HomeUiState(
                            loading = false,
                            state = BlockingState.Active.AllShorts,
                            policy = BlockingPolicy(enabled = true, blockedChannels = listOf("A", "B")),
                            health = ProtectionHealth(serviceEnabled = true, serviceRunning = true)
                        ),
                    onEvent = { events += it },
                    onOpenChannels = { opened++ }
                )
            }
        }
        compose.onNodeWithText("2 channels blocked").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Blocked channels").performClick()
        assertEquals(1, opened)
    }

    @Test
    fun recentsTipShowsOnceProtectionRunsOnPhonesThatCloseApps() {
        var manufacturer by mutableStateOf("vivo")
        var state by mutableStateOf(
            HomeUiState(
                loading = false,
                state = BlockingState.Active.AllShorts,
                policy = BlockingPolicy(enabled = true),
                health = ProtectionHealth(serviceEnabled = true, serviceRunning = true),
                recentsTipSeen = false
            )
        )
        compose.setContent { ReelsTheme { RecentsTip(state, onEvent = { events += it }, manufacturer = manufacturer) } }
        compose.onNodeWithText("Got it").performClick()
        assertTrue(HomeEvent.RecentsTipSeen in events)
        manufacturer = "samsung"
        compose.onNodeWithText("Got it").assertDoesNotExist()
        manufacturer = "vivo"
        state = state.copy(health = ProtectionHealth(serviceEnabled = false))
        compose.onNodeWithText("Got it").assertDoesNotExist()
        state =
            state.copy(health = ProtectionHealth(serviceEnabled = true, serviceRunning = true), recentsTipSeen = true)
        compose.onNodeWithText("Got it").assertDoesNotExist()
    }

    @Test
    fun messageIsShownAndAcknowledged() {
        show(HomeUiState(loading = false, message = HomeMessage.CommitmentActive))
        compose.onNodeWithText("commitment lock is active", substring = true).assertIsDisplayed()
        // Snackbar time is virtual: advance past its duration instead of waiting on the wall clock.
        compose.mainClock.advanceTimeBy(SNACKBAR_LONGER_THAN_SHORT_MS)
        compose.waitForIdle()
        assertTrue(HomeEvent.MessageShown in events)
    }

    @Test
    fun lockedStateOffersEmergencyUnlock() {
        show(
            HomeUiState(
                loading = false,
                state = BlockingState.LockedOut(Duration.ofMinutes(5), LimitAction.LockAllYouTube),
                policy = BlockingPolicy(enabled = true, mode = BlockMode.ShortsLimit()),
                health = ProtectionHealth(serviceEnabled = true, serviceRunning = true)
            )
        )
        compose.onNodeWithText("Emergency unlock").performScrollTo().performClick()
        assertTrue(HomeEvent.ShowEmergency(true) in events)
    }

    @Test
    fun switchedOnButServiceOffNeverClaimsBlocking() {
        show(
            HomeUiState(
                loading = false,
                state = BlockingState.Active.AllShorts,
                policy = BlockingPolicy(enabled = true),
                health = ProtectionHealth(serviceEnabled = false)
            )
        )
        compose.onNodeWithText("Not blocking right now").assertIsDisplayed()
        compose.onNodeWithText("Shorts and Reels are blocked").assertDoesNotExist()
    }

    @Test
    fun pinPromptIsShownWhenRequested() {
        show(HomeUiState(loading = false, pinPrompt = PinPromptState(visible = true)))
        compose.onNodeWithText("Enter your PIN").assertIsDisplayed()
        compose.onNodeWithText("Cancel").performClick()
        assertTrue(HomeEvent.DismissPin in events)
    }
}

private const val SNACKBAR_LONGER_THAN_SHORT_MS = 10_000L
