package com.nakibul.hassan.reelsblocker.feature.lock

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nakibul.hassan.reelsblocker.core.designsystem.theme.ReelsTheme
import com.nakibul.hassan.reelsblocker.core.domain.auth.AuthSession
import com.nakibul.hassan.reelsblocker.core.domain.auth.PinGate
import com.nakibul.hassan.reelsblocker.core.domain.protection.ProtectionGuard
import com.nakibul.hassan.reelsblocker.core.domain.time.TrustedClock
import com.nakibul.hassan.reelsblocker.core.domain.usecase.GuardedPolicyUpdate
import com.nakibul.hassan.reelsblocker.core.domain.usecase.ObservePolicyUseCase
import com.nakibul.hassan.reelsblocker.core.domain.usecase.RemovePinUseCase
import com.nakibul.hassan.reelsblocker.core.domain.usecase.SetAudienceUseCase
import com.nakibul.hassan.reelsblocker.core.domain.usecase.SetEmergencyUnlocksUseCase
import com.nakibul.hassan.reelsblocker.core.domain.usecase.SetPinUseCase
import com.nakibul.hassan.reelsblocker.core.domain.usecase.StartCommitmentUseCase
import com.nakibul.hassan.reelsblocker.core.domain.usecase.VerifyPinUseCase
import com.nakibul.hassan.reelsblocker.core.testing.FakePinRepository
import com.nakibul.hassan.reelsblocker.core.testing.FakePolicyRepository
import com.nakibul.hassan.reelsblocker.core.testing.FakeTimeSource
import com.nakibul.hassan.reelsblocker.core.testing.MainDispatcherRule
import java.time.Duration
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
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
class LockTest {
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
        LockViewModel(
            ObservePolicyUseCase(policies),
            pins,
            guard,
            session,
            SetPinUseCase(pins, policies, session),
            RemovePinUseCase(pins, policies, guard, session),
            StartCommitmentUseCase(policies, guard, clock),
            SetEmergencyUnlocksUseCase(policies, GuardedPolicyUpdate(policies, guard, session)),
            SetAudienceUseCase(policies, GuardedPolicyUpdate(policies, guard, session)),
            PinGate(VerifyPinUseCase(pins, clock, session))
        )
    }

    private fun TestScope.subscribe() {
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
    }

    private val ui get() = viewModel.uiState.value

    @Test
    fun pinSetupConfirmsAndChangeNeedsTheOldPin() =
        runTest {
            subscribe()
            viewModel.onEvent(LockEvent.StartPinSetup)
            viewModel.onEvent(LockEvent.PinEntered("2468"))
            assertTrue(ui.setup!!.confirming)
            viewModel.onEvent(LockEvent.PinEntered("1111"))
            assertTrue(ui.setup!!.mismatch)
            viewModel.onEvent(LockEvent.PinEntered("2468"))
            viewModel.onEvent(LockEvent.PinEntered("2468"))
            assertNull(ui.setup)
            assertEquals(LockMessage.PinSaved, ui.message)
            assertTrue(pins.isSet.first())
            assertTrue(policies.policy.value.lock.authRequired)

            session.revoke()
            viewModel.onEvent(LockEvent.StartPinSetup)
            assertTrue(ui.pinPrompt.visible)
            viewModel.onEvent(LockEvent.SubmitPin("2468"))
            assertTrue(ui.setup != null)
            viewModel.onEvent(LockEvent.CancelSetup)
            assertNull(ui.setup)

            viewModel.onEvent(LockEvent.RemovePin)
            assertEquals(LockMessage.PinRemoved, ui.message)
            assertFalse(pins.isSet.first())
            viewModel.onEvent(LockEvent.MessageShown)
            assertNull(ui.message)
        }

    @Test
    fun commitmentStartsAfterConfirmAndThenBlocksRelaxing() =
        runTest {
            subscribe()
            viewModel.onEvent(LockEvent.ChooseCommitment(Duration.ofDays(3)))
            viewModel.onEvent(LockEvent.ConfirmCommitment(true))
            assertTrue(ui.confirmCommitment)
            viewModel.onEvent(LockEvent.StartCommitment)
            assertEquals(LockMessage.CommitmentStarted, ui.message)
            assertEquals(Duration.ofDays(3), ui.commitmentRemaining)
            assertTrue(policies.policy.value.enabled)

            viewModel.onEvent(LockEvent.ChangeEmergencyUnlocks(-1))
            assertEquals(1, ui.emergencyUnlocks) // lowering is always allowed
            viewModel.onEvent(LockEvent.ChangeEmergencyUnlocks(1))
            assertEquals(LockMessage.CommitmentActive, ui.message)
            assertEquals(1, ui.emergencyUnlocks)
            viewModel.onEvent(LockEvent.DismissPin)
        }

    @Test
    fun screenShowsChoicesAndSetup() {
        val events = mutableListOf<LockEvent>()
        compose.setContent {
            ReelsTheme { LockScreen(LockUiState(pinSet = true), onEvent = { events += it }, onBack = {}) }
        }
        compose.onNodeWithText("3 days").performClick()
        compose.onNodeWithText("Commit for 1 day").performClick()
        compose.onNodeWithText("Change PIN").performClick()
        compose.onNodeWithText("Remove PIN").performClick()
        compose.onNodeWithContentDescription("More").performClick()
        assertEquals(
            listOf(
                LockEvent.ChooseCommitment(Duration.ofDays(3)),
                LockEvent.ConfirmCommitment(true),
                LockEvent.StartPinSetup,
                LockEvent.RemovePin,
                LockEvent.ChangeEmergencyUnlocks(1)
            ),
            events
        )
    }

    @Test
    fun setupScreenAndCommittedState() {
        val events = mutableListOf<LockEvent>()
        compose.setContent {
            ReelsTheme {
                LockScreen(LockUiState(setup = PinSetup(mismatch = true)), onEvent = { events += it }, onBack = {})
            }
        }
        compose.onNodeWithText("didn't match", substring = true).assertIsDisplayed()
        listOf("1", "2", "3", "4").forEach { compose.onNodeWithText(it).performClick() }
        compose.onNodeWithContentDescription("Confirm PIN").performClick()
        assertEquals(LockEvent.PinEntered("1234"), events.last())
    }

    @Test
    fun committedCardAndConfirmDialog() {
        compose.setContent {
            ReelsTheme {
                LockScreen(
                    LockUiState(
                        commitmentRemaining = Duration.ofHours(52),
                        confirmCommitment = true
                    ),
                    onEvent = {
                    },
                    onBack = {}
                )
            }
        }
        compose.onNodeWithText("Committed for another 2 days 4 hours").assertIsDisplayed()
        compose.onNodeWithText("This can't be undone", substring = true).assertIsDisplayed()
    }
}
