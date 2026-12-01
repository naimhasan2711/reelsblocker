package com.nakibul.hassan.reelsblocker.feature.home

import com.nakibul.hassan.reelsblocker.core.domain.protection.ProtectionGuard
import com.nakibul.hassan.reelsblocker.core.domain.state.BlockingStateCalculator
import com.nakibul.hassan.reelsblocker.core.domain.time.TrustedClock
import com.nakibul.hassan.reelsblocker.core.domain.usage.UsageCounterReducer
import com.nakibul.hassan.reelsblocker.core.domain.usecase.ObserveBlockingStateUseCase
import com.nakibul.hassan.reelsblocker.core.domain.usecase.ObservePolicyUseCase
import com.nakibul.hassan.reelsblocker.core.domain.usecase.ObserveProtectionHealthUseCase
import com.nakibul.hassan.reelsblocker.core.domain.usecase.SetBlockModeUseCase
import com.nakibul.hassan.reelsblocker.core.domain.usecase.TurnProtectionOffUseCase
import com.nakibul.hassan.reelsblocker.core.domain.usecase.TurnProtectionOnUseCase
import com.nakibul.hassan.reelsblocker.core.model.BlockMode
import com.nakibul.hassan.reelsblocker.core.model.BlockingState
import com.nakibul.hassan.reelsblocker.core.model.LimitAction
import com.nakibul.hassan.reelsblocker.core.model.LockSettings
import com.nakibul.hassan.reelsblocker.core.testing.FakePolicyRepository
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

    // Lazy: the view model must be created after MainDispatcherRule has replaced Dispatchers.Main.
    private val viewModel by lazy {
        HomeViewModel(
            observeState =
                ObserveBlockingStateUseCase(
                    policies,
                    FakeUsageCounterRepository(),
                    FakeTimeChangeSignal(),
                    BlockingStateCalculator(clock, UsageCounterReducer(clock))
                ),
            observePolicy = ObservePolicyUseCase(policies),
            health = ObserveProtectionHealthUseCase(health),
            turnOn = TurnProtectionOnUseCase(policies, clock),
            turnOff = TurnProtectionOffUseCase(policies, guard),
            setMode = SetBlockModeUseCase(policies, guard)
        )
    }

    /** Keeps the WhileSubscribed state flow hot so `uiState.value` tracks the sources. */
    private fun TestScope.subscribe() {
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
    }

    private val ui get() = viewModel.uiState.value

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
    fun pinLockReportsNeedsAuthentication() =
        runTest {
            policies.update { it.copy(enabled = true, lock = LockSettings(authRequired = true)) }
            subscribe()
            viewModel.onEvent(HomeEvent.SelectMode(ModeKind.Limit))
            assertEquals(HomeMessage.NeedsAuthentication, ui.message)
            assertEquals(BlockMode.BlockAllShorts, policies.policy.value.mode)
        }

    @Test
    fun modeLimitAndAllowanceEditing() =
        runTest {
            subscribe()
            viewModel.onEvent(HomeEvent.SelectMode(ModeKind.Limit))
            viewModel.onEvent(HomeEvent.ChangeLimit(+2))
            viewModel.onEvent(HomeEvent.SetLimitAction(LimitAction.BlockShortsOnly))
            val limit = policies.policy.value.mode as BlockMode.ShortsLimit
            assertEquals(12, limit.limit)
            assertEquals(LimitAction.BlockShortsOnly, limit.onLimit)
            assertEquals(ModeKind.Limit, ui.modeKind)

            viewModel.onEvent(HomeEvent.ChangeLimit(-500))
            assertEquals(1, (policies.policy.value.mode as BlockMode.ShortsLimit).limit)
            viewModel.onEvent(HomeEvent.SelectMode(ModeKind.Limit)) // same mode: no change, keeps settings
            assertEquals(1, (policies.policy.value.mode as BlockMode.ShortsLimit).limit)

            viewModel.onEvent(HomeEvent.SelectMode(ModeKind.Allowance))
            viewModel.onEvent(HomeEvent.ChangeAllowance(+5))
            viewModel.onEvent(HomeEvent.ChangeLimit(+1)) // ignored outside limit mode
            viewModel.onEvent(HomeEvent.SetLimitAction(LimitAction.LockAllYouTube)) // ignored too
            assertEquals(Duration.ofMinutes(20), (policies.policy.value.mode as BlockMode.TimeAllowance).allowance)
            assertEquals(ModeKind.Allowance, ui.modeKind)

            viewModel.onEvent(HomeEvent.SelectMode(ModeKind.AllShorts))
            viewModel.onEvent(HomeEvent.ChangeAllowance(+5)) // ignored outside allowance mode
            assertEquals(BlockMode.BlockAllShorts, policies.policy.value.mode)
            assertEquals(ModeKind.AllShorts, ui.modeKind)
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
