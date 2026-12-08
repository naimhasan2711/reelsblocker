package com.nakibul.hassan.reelsblocker.feature.onboarding

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nakibul.hassan.reelsblocker.core.designsystem.theme.ReelsTheme
import com.nakibul.hassan.reelsblocker.core.domain.auth.AuthSession
import com.nakibul.hassan.reelsblocker.core.domain.protection.ProtectionGuard
import com.nakibul.hassan.reelsblocker.core.domain.time.TrustedClock
import com.nakibul.hassan.reelsblocker.core.domain.usecase.GuardedPolicyUpdate
import com.nakibul.hassan.reelsblocker.core.domain.usecase.ObserveProtectionHealthUseCase
import com.nakibul.hassan.reelsblocker.core.domain.usecase.SetAudienceUseCase
import com.nakibul.hassan.reelsblocker.core.domain.usecase.SetBlockModeUseCase
import com.nakibul.hassan.reelsblocker.core.domain.usecase.TurnProtectionOnUseCase
import com.nakibul.hassan.reelsblocker.core.model.Audience
import com.nakibul.hassan.reelsblocker.core.model.BlockMode
import com.nakibul.hassan.reelsblocker.core.model.ProtectionHealth
import com.nakibul.hassan.reelsblocker.core.testing.FakePinRepository
import com.nakibul.hassan.reelsblocker.core.testing.FakePolicyRepository
import com.nakibul.hassan.reelsblocker.core.testing.FakePreferencesRepository
import com.nakibul.hassan.reelsblocker.core.testing.FakeProtectionHealthRepository
import com.nakibul.hassan.reelsblocker.core.testing.FakeTimeSource
import com.nakibul.hassan.reelsblocker.core.testing.MainDispatcherRule
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class OnboardingTest {
    @get:Rule(order = 0)
    val main = MainDispatcherRule()

    @get:Rule(order = 1)
    val compose = createComposeRule()

    private val time = FakeTimeSource()
    private val clock = TrustedClock(time)
    private val policies = FakePolicyRepository()
    private val prefs = FakePreferencesRepository()
    private val health = FakeProtectionHealthRepository()

    private val viewModel by lazy {
        OnboardingViewModel(
            prefs,
            ObserveProtectionHealthUseCase(health),
            SetBlockModeUseCase(policies, ProtectionGuard(clock)),
            SetAudienceUseCase(
                policies,
                GuardedPolicyUpdate(policies, ProtectionGuard(clock), AuthSession(FakePinRepository(), time))
            ),
            TurnProtectionOnUseCase(policies, clock)
        )
    }

    private fun TestScope.subscribe() {
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
    }

    @Test
    fun pagesAdvanceSkipAndFinishWithTheChosenMode() =
        runTest {
            subscribe()
            viewModel.configure(notificationPermissionNeeded = false)
            assertFalse(OnboardingPage.Alerts in viewModel.uiState.value.pages)
            viewModel.onEvent(OnboardingEvent.Next)
            assertEquals(OnboardingPage.Audience, viewModel.uiState.value.current)
            viewModel.onEvent(OnboardingEvent.SelectAudience(Audience.Child))
            viewModel.onEvent(OnboardingEvent.Next)
            assertEquals(OnboardingPage.Disclosure, viewModel.uiState.value.current)
            viewModel.onEvent(OnboardingEvent.DeclineDisclosure)
            assertEquals(OnboardingPage.Battery, viewModel.uiState.value.current)
            viewModel.onEvent(OnboardingEvent.Back)
            assertEquals(OnboardingPage.Service, viewModel.uiState.value.current)
            viewModel.onEvent(OnboardingEvent.Resumed)
            assertEquals(1, health.refreshes)
            repeat(5) { viewModel.onEvent(OnboardingEvent.Next) }
            assertTrue(viewModel.uiState.value.isLast)
            viewModel.onEvent(OnboardingEvent.SelectMode(StartMode.Limit))
            viewModel.onEvent(OnboardingEvent.Finish)
            assertEquals(OnboardingEffect.Finished, viewModel.effects.first())
            assertTrue(policies.policy.value.enabled)
            assertTrue(policies.policy.value.mode is BlockMode.ShortsLimit)
            assertTrue(prefs.preferences.value.onboardingCompleted)
            assertEquals(Audience.Child, policies.policy.value.lock.audience)
        }

    @Test
    fun settingsShortcutsBecomeEffects() =
        runTest {
            viewModel.onEvent(OnboardingEvent.OpenAccessibilitySettings)
            viewModel.onEvent(OnboardingEvent.RequestNotifications)
            viewModel.onEvent(OnboardingEvent.OpenBatterySettings)
            assertEquals(OnboardingEffect.OpenAccessibilitySettings, viewModel.effects.first())
            assertEquals(OnboardingEffect.RequestNotifications, viewModel.effects.first())
            assertEquals(OnboardingEffect.OpenBatterySettings, viewModel.effects.first())
            viewModel.onEvent(OnboardingEvent.SelectMode(StartMode.Allowance))
            viewModel.onEvent(OnboardingEvent.Finish)
            viewModel.effects.first()
            assertTrue(policies.policy.value.mode is BlockMode.TimeAllowance)
        }

    @Test
    fun everyPageRendersAndSendsItsAction() {
        val events = mutableListOf<OnboardingEvent>()
        var state by mutableStateOf(OnboardingUiState(health = ProtectionHealth(batteryRestricted = true)))
        compose.setContent { ReelsTheme { OnboardingScreen(state, { events += it }, manufacturer = "samsung") } }
        compose.onNodeWithText("Get started").performClick()
        val checks =
            listOf(
                OnboardingPage.Audience to "Continue",
                OnboardingPage.Disclosure to "Agree & continue",
                OnboardingPage.Service to "Open Accessibility settings",
                OnboardingPage.Alerts to "Allow notifications",
                OnboardingPage.Battery to "Open battery settings",
                OnboardingPage.Mode to "Start blocking"
            )
        checks.forEach { (page, button) ->
            state = state.copy(page = state.pages.indexOf(page))
            compose.onNodeWithText(button).performClick()
        }
        compose.onNodeWithText("Daily limit").performClick()
        state = state.copy(page = state.pages.indexOf(OnboardingPage.Audience))
        compose.onNodeWithText("My child").performClick()
        assertEquals(
            listOf(
                OnboardingEvent.Next,
                OnboardingEvent.Next,
                OnboardingEvent.Next,
                OnboardingEvent.OpenAccessibilitySettings,
                OnboardingEvent.RequestNotifications,
                OnboardingEvent.OpenBatterySettings,
                OnboardingEvent.Finish,
                OnboardingEvent.SelectMode(StartMode.Limit),
                OnboardingEvent.SelectAudience(Audience.Child)
            ),
            events
        )
    }

    @Test
    fun enabledServiceAndExemptBatteryShowSuccess() {
        val ok = ProtectionHealth(serviceEnabled = true, serviceRunning = true, batteryRestricted = false)
        compose.setContent {
            ReelsTheme {
                OnboardingScreen(
                    OnboardingUiState(
                        page = OnboardingPage.entries.indexOf(OnboardingPage.Service),
                        health = ok
                    ),
                    {
                    },
                    manufacturer = "google"
                )
            }
        }
        compose.onNodeWithText("Reels Blocker is on").assertIsDisplayed()
    }
}
