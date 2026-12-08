package com.nakibul.hassan.reelsblocker.feature.settings

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nakibul.hassan.reelsblocker.core.designsystem.theme.ReelsTheme
import com.nakibul.hassan.reelsblocker.core.domain.auth.AuthSession
import com.nakibul.hassan.reelsblocker.core.domain.auth.PinGate
import com.nakibul.hassan.reelsblocker.core.domain.protection.ProtectionGuard
import com.nakibul.hassan.reelsblocker.core.domain.time.TrustedClock
import com.nakibul.hassan.reelsblocker.core.domain.usecase.GuardedPolicyUpdate
import com.nakibul.hassan.reelsblocker.core.domain.usecase.ObservePolicyUseCase
import com.nakibul.hassan.reelsblocker.core.domain.usecase.ObserveProtectionHealthUseCase
import com.nakibul.hassan.reelsblocker.core.domain.usecase.SetDailyResetTimeUseCase
import com.nakibul.hassan.reelsblocker.core.domain.usecase.VerifyPinUseCase
import com.nakibul.hassan.reelsblocker.core.model.LockSettings
import com.nakibul.hassan.reelsblocker.core.model.ProtectionHealth
import com.nakibul.hassan.reelsblocker.core.model.RulesCheckResult
import com.nakibul.hassan.reelsblocker.core.model.RulesOrigin
import com.nakibul.hassan.reelsblocker.core.testing.FakePinRepository
import com.nakibul.hassan.reelsblocker.core.testing.FakePolicyRepository
import com.nakibul.hassan.reelsblocker.core.testing.FakePreferencesRepository
import com.nakibul.hassan.reelsblocker.core.testing.FakeProtectionHealthRepository
import com.nakibul.hassan.reelsblocker.core.testing.FakeRulesUpdateRepository
import com.nakibul.hassan.reelsblocker.core.testing.FakeTimeSource
import com.nakibul.hassan.reelsblocker.core.testing.MainDispatcherRule
import java.time.Duration
import java.time.LocalTime
import kotlinx.coroutines.ExperimentalCoroutinesApi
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
class SettingsTest {
    @get:Rule(order = 0)
    val main = MainDispatcherRule()

    @get:Rule(order = 1)
    val compose = createComposeRule()

    private val time = FakeTimeSource()
    private val clock = TrustedClock(time)
    private val guard = ProtectionGuard(clock)
    private val policies = FakePolicyRepository()
    private val prefs = FakePreferencesRepository()
    private val pins = FakePinRepository()
    private val session = AuthSession(pins, time)
    private val health = FakeProtectionHealthRepository()
    private val rules = FakeRulesUpdateRepository()

    private val viewModel by lazy {
        SettingsViewModel(
            ObservePolicyUseCase(policies),
            pins,
            prefs,
            ObserveProtectionHealthUseCase(health),
            guard,
            SetDailyResetTimeUseCase(GuardedPolicyUpdate(policies, guard, session)),
            PinGate(VerifyPinUseCase(pins, clock, session)),
            rules
        )
    }

    private fun TestScope.subscribe() {
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
    }

    private val ui get() = viewModel.uiState.value

    @Test
    fun preferencesToggleAndResetTimeIsGuarded() =
        runTest {
            subscribe()
            viewModel.onEvent(SettingsEvent.SetAlerts(false))
            viewModel.onEvent(SettingsEvent.SetDynamicColor(true))
            viewModel.onEvent(SettingsEvent.SetReduceMotion(true))
            viewModel.onEvent(SettingsEvent.SetReduceTransparency(true))
            assertTrue(ui.preferences.reduceTransparency)
            assertFalse(ui.preferences.protectionAlerts)
            assertTrue(ui.preferences.dynamicColor && ui.preferences.reduceMotion)

            pins.store("2468")
            policies.update { it.copy(enabled = true, lock = LockSettings(authRequired = true)) }
            viewModel.onEvent(SettingsEvent.ShowResetPicker(true))
            assertTrue(ui.showResetPicker)
            viewModel.onEvent(SettingsEvent.SetResetTime(LocalTime.of(4, 0)))
            assertFalse(ui.showResetPicker)
            assertTrue(ui.pinPrompt.visible)
            viewModel.onEvent(SettingsEvent.SubmitPin("2468"))
            assertEquals(LocalTime.of(4, 0), policies.policy.value.dailyResetTime)
            assertTrue(ui.pinSet)
        }

    @Test
    fun commitmentBlocksRelaxingAndIsShown() =
        runTest {
            policies.update {
                it.copy(enabled = true, lock = LockSettings(commitment = clock.deadlineAfter(Duration.ofHours(3))))
            }
            subscribe()
            assertEquals(Duration.ofHours(3), ui.commitmentRemaining)
            viewModel.onEvent(SettingsEvent.SetResetTime(LocalTime.of(2, 0)))
            assertTrue(ui.commitmentBlocked)
            viewModel.onEvent(SettingsEvent.MessageShown)
            assertFalse(ui.commitmentBlocked)
            viewModel.onEvent(SettingsEvent.ShowLicenses(true))
            assertTrue(ui.showLicenses)
            viewModel.onEvent(SettingsEvent.DismissPin)
            viewModel.onEvent(SettingsEvent.Resumed)
            assertEquals(1, health.refreshes)
        }

    @Test
    fun screenRoutesTapsToCallbacksAndEvents() {
        val events = mutableListOf<SettingsEvent>()
        val opened = mutableListOf<String>()
        compose.setContent {
            ReelsTheme {
                SettingsScreen(
                    state =
                        SettingsUiState(
                            health = ProtectionHealth(
                                serviceEnabled = true,
                                serviceRunning = true,
                                batteryRestricted = true
                            ),
                            showLicenses = true
                        ),
                    device = DeviceInfo(
                        "1.2.3",
                        "vivo",
                        notificationsEnabled = false,
                        supportsDynamicColor = true,
                        samsungBrowserInstalled = true
                    ),
                    onEvent = { events += it },
                    onOpenSchedules = { opened += "schedules" },
                    onOpenLock = { opened += "lock" },
                    onOpenBattery = { opened += "battery" },
                    onOpenNotifications = { opened += "notifications" },
                    licenseText = { "SIL OPEN FONT LICENSE" }
                )
            }
        }
        compose.onNodeWithText("SIL OPEN FONT LICENSE").assertIsDisplayed()
        compose.onNodeWithText("OK").performClick()
        compose.onNodeWithText("Schedules").performClick()
        compose.onNodeWithText("Lock & PIN").performClick()
        compose.onNodeWithText("Daily reset").performClick()
        compose.onNodeWithText("Notifications are off", substring = true).assertIsDisplayed()
        compose.onNodeWithText("Allow notifications").performClick()
        compose.onNodeWithText("Restricted", substring = true).performScrollTo().performClick()
        compose.onNodeWithText("Background power consumption", substring = true).performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Samsung Browser isn't covered").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Reduce motion").performScrollTo().performSemanticsAction(SemanticsActions.OnClick)
        compose.onNodeWithText("Wallpaper colors").performScrollTo().performSemanticsAction(SemanticsActions.OnClick)
        compose.onNodeWithText("Reduce transparency").performScrollTo().performSemanticsAction(SemanticsActions.OnClick)
        compose.onNodeWithText("Version 1.2.3").performScrollTo().assertIsDisplayed()
        assertEquals(listOf("schedules", "lock", "notifications", "battery"), opened)
        assertTrue(SettingsEvent.ShowLicenses(false) in events)
        assertTrue(SettingsEvent.ShowResetPicker(true) in events)
        assertTrue(SettingsEvent.SetReduceMotion(true) in events)
        assertTrue(SettingsEvent.SetDynamicColor(true) in events)
        assertTrue(SettingsEvent.SetReduceTransparency(true) in events)
    }

    @Test
    fun checkingRulesAppliesAnUpdateAndReportsIt() =
        runTest {
            subscribe()
            rules.nextResult = RulesCheckResult.UPDATED
            viewModel.onEvent(SettingsEvent.CheckRules)
            val state = viewModel.uiState.value
            assertEquals(1, rules.checks)
            assertEquals(2, state.rules.version)
            assertEquals(RulesOrigin.REMOTE, state.rules.origin)
            assertEquals(RulesCheckResult.UPDATED, state.rulesResult)
            assertFalse(state.rulesChecking)
            viewModel.onEvent(SettingsEvent.RulesResultShown)
            assertEquals(null, viewModel.uiState.value.rulesResult)
        }
}
