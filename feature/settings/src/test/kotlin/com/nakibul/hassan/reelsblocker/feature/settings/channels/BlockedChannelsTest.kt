package com.nakibul.hassan.reelsblocker.feature.settings.channels

import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nakibul.hassan.reelsblocker.core.designsystem.theme.ReelsTheme
import com.nakibul.hassan.reelsblocker.core.domain.auth.AuthSession
import com.nakibul.hassan.reelsblocker.core.domain.auth.PinGate
import com.nakibul.hassan.reelsblocker.core.domain.protection.ProtectionGuard
import com.nakibul.hassan.reelsblocker.core.domain.time.TrustedClock
import com.nakibul.hassan.reelsblocker.core.domain.usecase.AddBlockedChannelUseCase
import com.nakibul.hassan.reelsblocker.core.domain.usecase.GuardedPolicyUpdate
import com.nakibul.hassan.reelsblocker.core.domain.usecase.ObservePolicyUseCase
import com.nakibul.hassan.reelsblocker.core.domain.usecase.RemoveBlockedChannelUseCase
import com.nakibul.hassan.reelsblocker.core.domain.usecase.VerifyPinUseCase
import com.nakibul.hassan.reelsblocker.core.model.LockSettings
import com.nakibul.hassan.reelsblocker.core.testing.FakePinRepository
import com.nakibul.hassan.reelsblocker.core.testing.FakePolicyRepository
import com.nakibul.hassan.reelsblocker.core.testing.FakeTimeSource
import com.nakibul.hassan.reelsblocker.core.testing.MainDispatcherRule
import java.time.Duration
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class BlockedChannelsTest {
    @get:Rule(order = 0)
    val main = MainDispatcherRule()

    @get:Rule(order = 1)
    val compose = createComposeRule()

    private val time = FakeTimeSource()
    private val clock = TrustedClock(time)
    private val guard = ProtectionGuard(clock)
    private val policies = FakePolicyRepository()
    private val pins = FakePinRepository()
    private val session = AuthSession(pins, time)

    private val viewModel by lazy {
        BlockedChannelsViewModel(
            ObservePolicyUseCase(policies),
            AddBlockedChannelUseCase(policies),
            RemoveBlockedChannelUseCase(GuardedPolicyUpdate(policies, guard, session)),
            PinGate(VerifyPinUseCase(pins, clock, session))
        )
    }

    private fun TestScope.subscribe() {
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
    }

    private val ui get() = viewModel.uiState.value

    @Test
    fun addingIsFreeAndUnblockingAsksForThePinThenOffersUndo() =
        runTest {
            subscribe()
            pins.store("2468")
            policies.update { it.copy(enabled = true, lock = LockSettings(authRequired = true)) }
            viewModel.onEvent(BlockedChannelsEvent.Add("Fixture Channel"))
            assertEquals(listOf("Fixture Channel"), ui.channels)

            viewModel.onEvent(BlockedChannelsEvent.Remove("Fixture Channel"))
            assertTrue(ui.pinPrompt.visible)
            assertNull(ui.message)
            viewModel.onEvent(BlockedChannelsEvent.SubmitPin("2468"))
            assertTrue(ui.channels.isEmpty())
            assertEquals(ChannelsMessage.Unblocked("Fixture Channel"), ui.message)
            viewModel.onEvent(BlockedChannelsEvent.MessageShown)
            assertNull(ui.message)
        }

    @Test
    fun aCommitmentLockKeepsTheChannelAndSaysWhy() =
        runTest {
            subscribe()
            policies.update {
                it.copy(
                    enabled = true,
                    blockedChannels = listOf("Fixture Channel"),
                    lock = LockSettings(commitment = clock.deadlineAfter(Duration.ofHours(2)))
                )
            }
            viewModel.onEvent(BlockedChannelsEvent.Remove("Fixture Channel"))
            assertEquals(listOf("Fixture Channel"), ui.channels)
            assertEquals(ChannelsMessage.CommitmentActive, ui.message)
            viewModel.onEvent(BlockedChannelsEvent.DismissPin)
            assertFalse(ui.pinPrompt.visible)
        }

    @Test
    fun screenAddsTrimmedNamesRejectsDuplicatesAndUnblocks() {
        val events = mutableListOf<BlockedChannelsEvent>()
        compose.setContent {
            ReelsTheme {
                BlockedChannelsScreen(
                    state = BlockedChannelsUiState(channels = listOf("Fixture Channel"), loading = false),
                    onEvent = { events += it },
                    onBack = {}
                )
            }
        }
        compose.onNodeWithText("Blocked · 1 of 50").assertExists()
        compose.onNodeWithText("Channel name").performTextInput("fixture channel")
        compose.onNodeWithText("Already blocked").assertExists()
        compose.onNodeWithContentDescription("Block channel").assertIsNotEnabled()
        compose.onNodeWithText("fixture channel").performTextReplacement("Another One")
        compose.onNodeWithContentDescription("Block channel").performClick()
        compose.onNodeWithContentDescription("Options for Fixture Channel").performClick()
        compose.onNodeWithText("Find on YouTube").assertExists()
        compose.onNodeWithText("Unblock").performClick()
        assertTrue(BlockedChannelsEvent.Add("Another One") in events)
        assertTrue(BlockedChannelsEvent.Remove("Fixture Channel") in events)
    }

    @Test
    fun searchFiltersTheListAndClosingShowsItAllAgain() {
        compose.setContent {
            ReelsTheme {
                BlockedChannelsScreen(
                    BlockedChannelsUiState(listOf("Fixture Channel", "Morning Show"), loading = false),
                    {},
                    {}
                )
            }
        }
        compose.onNodeWithContentDescription("Search blocked channels").performClick()
        compose.onNodeWithContentDescription("Search blocked channels").performTextInput("morn")
        compose.onNodeWithText("Morning Show").assertExists()
        compose.onNodeWithText("Fixture Channel").assertDoesNotExist()
        compose.onNodeWithContentDescription("Search blocked channels").performTextInput("zzz")
        compose.onNodeWithText("No blocked channel matches", substring = true).assertExists()
        compose.onNodeWithContentDescription("Close search").performClick()
        compose.onNodeWithText("Fixture Channel").assertExists()
    }

    @Test
    fun emptyListShowsTheEmptyState() {
        compose.setContent {
            ReelsTheme { BlockedChannelsScreen(BlockedChannelsUiState(loading = false), {}, {}) }
        }
        compose.onNodeWithText("No blocked channels").assertExists()
    }
}
