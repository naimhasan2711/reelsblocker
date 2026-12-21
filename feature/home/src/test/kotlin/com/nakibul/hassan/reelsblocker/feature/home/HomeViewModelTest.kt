package com.nakibul.hassan.reelsblocker.feature.home

import com.nakibul.hassan.reelsblocker.core.domain.auth.AuthSession
import com.nakibul.hassan.reelsblocker.core.domain.auth.PinGate
import com.nakibul.hassan.reelsblocker.core.domain.protection.ProtectionGuard
import com.nakibul.hassan.reelsblocker.core.domain.state.BlockingStateCalculator
import com.nakibul.hassan.reelsblocker.core.domain.time.TrustedClock
import com.nakibul.hassan.reelsblocker.core.domain.usage.UsageCounterReducer
import com.nakibul.hassan.reelsblocker.core.domain.usecase.EmergencyUnlockUseCase
import com.nakibul.hassan.reelsblocker.core.domain.usecase.ObserveBlockingStateUseCase
import com.nakibul.hassan.reelsblocker.core.domain.usecase.ObservePolicyUseCase
import com.nakibul.hassan.reelsblocker.core.domain.usecase.ObserveProtectionHealthUseCase
import com.nakibul.hassan.reelsblocker.core.domain.usecase.SetBlockModeUseCase
import com.nakibul.hassan.reelsblocker.core.domain.usecase.SetPlatformBlockedUseCase
import com.nakibul.hassan.reelsblocker.core.domain.usecase.TurnProtectionOffUseCase
import com.nakibul.hassan.reelsblocker.core.domain.usecase.TurnProtectionOnUseCase
import com.nakibul.hassan.reelsblocker.core.domain.usecase.VerifyPinUseCase
import com.nakibul.hassan.reelsblocker.core.model.BlockMode
import com.nakibul.hassan.reelsblocker.core.model.BlockingState
import com.nakibul.hassan.reelsblocker.core.model.LimitAction
import com.nakibul.hassan.reelsblocker.core.model.LockSettings
import com.nakibul.hassan.reelsblocker.core.model.ShortsPlatform
import com.nakibul.hassan.reelsblocker.core.testing.FakePinRepository
import com.nakibul.hassan.reelsblocker.core.testing.FakePolicyRepository
import com.nakibul.hassan.reelsblocker.core.testing.FakePreferencesRepository
import com.nakibul.hassan.reelsblocker.core.testing.FakeProtectionHealthRepository
import com.nakibul.hassan.reelsblocker.core.testing.FakeTimeChangeSignal
import com.nakibul.hassan.reelsblocker.core.testing.FakeTimeSource
import com.nakibul.hassan.reelsblocker.core.testing.FakeUsageCounterRepository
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

@OptIn(ExperimentalCoroutinesApi::class)
class HomeViewModelTest {
    @get:Rule
    val main = MainDispatcherRule()

    private val time = FakeTimeSource()
    private val clock = TrustedClock(time)
    private val policies = FakePolicyRepository()
    private val health = FakeProtectionHealthRepository()
    private val guard = ProtectionGuard(clock)
    private val pins = FakePinRepository()
    private val counters = FakeUsageCounterRepository()
    private val session = AuthSession(pins, time)
    private val preferences = FakePreferencesRepository()

    // Lazy: the view model must be created after MainDispatcherRule has replaced Dispatchers.Main.
    private val viewModel by lazy {
        HomeViewModel(
            observeState =
                ObserveBlockingStateUseCase(
                    policies,
                    counters,
                    FakeTimeChangeSignal(),
                    BlockingStateCalculator(clock, UsageCounterReducer(clock))
                ),
            observePolicy = ObservePolicyUseCase(policies),
            health = ObserveProtectionHealthUseCase(health),
            turnOn = TurnProtectionOnUseCase(policies, clock),
            turnOff = TurnProtectionOffUseCase(policies, guard),
            setMode = SetBlockModeUseCase(policies, guard),
            setPlatform = SetPlatformBlockedUseCase(policies, guard),
            emergencyUnlock = EmergencyUnlockUseCase(policies, counters, UsageCounterReducer(clock), guard),
            session = session,
            gate = PinGate(VerifyPinUseCase(pins, clock, session)),
            preferences = preferences
        )
    }

    /** Keeps the WhileSubscribed state flow hot so `uiState.value` tracks the sources. */
    private fun TestScope.subscribe() {
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
    }

    private val ui get() = viewModel.uiState.value

    @Test
    fun recentsTipIsRememberedOnceSeen() =
        runTest {
            subscribe()
            assertFalse(ui.recentsTipSeen)
            viewModel.onEvent(HomeEvent.RecentsTipSeen)
            assertTrue(ui.recentsTipSeen)
            assertTrue(preferences.preferences.value.recentsTipSeen)
        }

    @Test
    fun turningOnWithDelayStartsPending() =
        runTest {
            subscribe()
            viewModel.onEvent(HomeEvent.SelectDelay(15))
            viewModel.onEvent(HomeEvent.SetEnabled(true))
            assertEquals(BlockingState.Pending(Duration.ofMinutes(15)), ui.state)
            assertEquals(15, ui.delayMinutes)
            assertFalse(ui.loading)
        }

    @Test
    fun turningOffWorksWithoutLocks() =
        runTest {
            subscribe()
            viewModel.onEvent(HomeEvent.SetEnabled(true))
            assertEquals(BlockingState.Active.AllShorts, ui.state)
            viewModel.onEvent(HomeEvent.SetEnabled(false))
            assertEquals(BlockingState.Off, ui.state)
        }

    @Test
    fun turningOffIsDeniedDuringACommitment() =
        runTest {
            policies.update {
                it.copy(enabled = true, lock = LockSettings(commitment = clock.deadlineAfter(Duration.ofHours(1))))
            }
            subscribe()
            viewModel.onEvent(HomeEvent.SetEnabled(false))
            assertEquals(HomeMessage.CommitmentActive, ui.message)
            assertTrue(ui.policy.enabled)
            viewModel.onEvent(HomeEvent.MessageShown)
            assertNull(ui.message)
        }

    @Test
    fun pinLockAsksForThePinAndRetriesTheChange() =
        runTest {
            pins.store("2468")
            policies.update { it.copy(enabled = true, lock = LockSettings(authRequired = true)) }
            subscribe()
            viewModel.onEvent(HomeEvent.SelectMode(ModeKind.Limit, ShortsPlatform.YouTube))
            assertTrue(ui.pinPrompt.visible)
            assertEquals(BlockMode.BlockAllShorts, policies.policy.value.mode)
            viewModel.onEvent(HomeEvent.SubmitPin("0000"))
            assertTrue(ui.pinPrompt.error != null)
            viewModel.onEvent(HomeEvent.SubmitPin("2468"))
            assertFalse(ui.pinPrompt.visible)
            assertTrue(policies.policy.value.mode is BlockMode.ShortsLimit)
            viewModel.onEvent(HomeEvent.SetEnabled(false)) // session still open: no second prompt
            assertFalse(policies.policy.value.enabled)
        }

    @Test
    fun dismissingThePinPromptChangesNothing() =
        runTest {
            pins.store("2468")
            policies.update { it.copy(enabled = true, lock = LockSettings(authRequired = true)) }
            subscribe()
            viewModel.onEvent(HomeEvent.SetEnabled(false))
            assertTrue(ui.pinPrompt.visible)
            viewModel.onEvent(HomeEvent.DismissPin)
            assertFalse(ui.pinPrompt.visible)
            assertTrue(policies.policy.value.enabled)
        }

    @Test
    fun emergencyUnlockClearsALockOnceThenReportsTheBudget() =
        runTest {
            policies.update {
                it.copy(
                    enabled = true,
                    mode = BlockMode.ShortsLimit(limit = 1),
                    lock = LockSettings(emergencyUnlocksPerPeriod = 1)
                )
            }
            counters.update {
                UsageCounterReducer(
                    clock
                ).newCounter(
                    policies.policy.value
                ).copy(shortsCount = 1, lock = clock.deadlineAfter(Duration.ofHours(1)))
            }
            subscribe()
            assertTrue(ui.state is BlockingState.LockedOut)
            assertTrue(ui.emergencyAvailable)
            viewModel.onEvent(HomeEvent.ShowEmergency(true))
            assertTrue(ui.showEmergency)
            viewModel.onEvent(HomeEvent.ConfirmEmergency)
            assertFalse(ui.showEmergency)
            assertEquals(HomeMessage.EmergencyUnlocked, ui.message)
            assertEquals(0, counters.counter.value?.shortsCount)
            counters.update { it!!.copy(lock = clock.deadlineAfter(Duration.ofHours(1))) }
            viewModel.onEvent(HomeEvent.ConfirmEmergency)
            assertEquals(HomeMessage.NoUnlocksLeft, ui.message)
        }

    @Test
    fun modeLimitAndAllowanceEditing() =
        runTest {
            subscribe()
            viewModel.onEvent(HomeEvent.SelectMode(ModeKind.Limit, ShortsPlatform.YouTube))
            viewModel.onEvent(HomeEvent.ChangeLimit(+2, ShortsPlatform.YouTube))
            viewModel.onEvent(HomeEvent.SetLimitAction(LimitAction.BlockShortsOnly))
            val limit = policies.policy.value.mode as BlockMode.ShortsLimit
            assertEquals(12, limit.limit)
            assertEquals(LimitAction.BlockShortsOnly, limit.onLimit)
            assertEquals(ModeKind.Limit, ui.modeKind(ShortsPlatform.YouTube))

            viewModel.onEvent(HomeEvent.ChangeLimit(-500, ShortsPlatform.YouTube))
            assertEquals(1, (policies.policy.value.mode as BlockMode.ShortsLimit).limit)
            // Same mode: no change, keeps settings.
            viewModel.onEvent(HomeEvent.SelectMode(ModeKind.Limit, ShortsPlatform.YouTube))
            assertEquals(1, (policies.policy.value.mode as BlockMode.ShortsLimit).limit)

            viewModel.onEvent(HomeEvent.SelectMode(ModeKind.Allowance, ShortsPlatform.YouTube))
            viewModel.onEvent(HomeEvent.ChangeAllowance(+5, ShortsPlatform.YouTube))
            viewModel.onEvent(HomeEvent.ChangeLimit(+1, ShortsPlatform.YouTube)) // ignored outside limit mode
            viewModel.onEvent(HomeEvent.SetLimitAction(LimitAction.LockAllYouTube)) // ignored too
            assertEquals(Duration.ofMinutes(20), (policies.policy.value.mode as BlockMode.TimeAllowance).allowance)
            assertEquals(ModeKind.Allowance, ui.modeKind(ShortsPlatform.YouTube))
            // Steps land on multiples of 5, and 1 is the floor: 20 → 15 → 10 → 5 → 1 → 5.
            val allowance = { (policies.policy.value.mode as BlockMode.TimeAllowance).allowance.toMinutes() }
            listOf(15L, 10L, 5L, 1L, 1L).forEach { expected ->
                viewModel.onEvent(HomeEvent.ChangeAllowance(-5, ShortsPlatform.YouTube))
                assertEquals(expected, allowance())
            }
            viewModel.onEvent(HomeEvent.ChangeAllowance(+5, ShortsPlatform.YouTube))
            assertEquals(5L, allowance())
            viewModel.onEvent(HomeEvent.ChangeAllowance(+5, ShortsPlatform.YouTube))
            viewModel.onEvent(HomeEvent.ChangeAllowance(+5, ShortsPlatform.YouTube))
            viewModel.onEvent(HomeEvent.ChangeAllowance(+5, ShortsPlatform.YouTube))

            viewModel.onEvent(HomeEvent.SelectMode(ModeKind.AllShorts, ShortsPlatform.YouTube))
            viewModel.onEvent(HomeEvent.ChangeAllowance(+5, ShortsPlatform.YouTube)) // ignored outside allowance mode
            assertEquals(BlockMode.BlockAllShorts, policies.policy.value.mode)
            assertEquals(ModeKind.AllShorts, ui.modeKind(ShortsPlatform.YouTube))
        }

    @Test
    fun disclosureFlowOpensAccessibilitySettings() =
        runTest {
            subscribe()
            viewModel.onEvent(HomeEvent.FixProtection)
            assertTrue(ui.showDisclosure)
            viewModel.onEvent(HomeEvent.DisclosureDismissed)
            assertFalse(ui.showDisclosure)
            viewModel.onEvent(HomeEvent.FixProtection)
            viewModel.onEvent(HomeEvent.DisclosureAccepted)
            assertFalse(ui.showDisclosure)
            assertEquals(HomeEffect.OpenAccessibilitySettings, viewModel.effects.first())
        }

    @Test
    fun resumingRefreshesServiceHealth() {
        viewModel.onEvent(HomeEvent.Resumed)
        assertEquals(1, health.refreshes)
    }
}
