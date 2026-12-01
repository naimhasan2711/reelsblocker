package com.nakibul.hassan.reelsblocker.feature.schedule

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onFirst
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
import com.nakibul.hassan.reelsblocker.core.domain.usecase.SetSchedulesUseCase
import com.nakibul.hassan.reelsblocker.core.domain.usecase.VerifyPinUseCase
import com.nakibul.hassan.reelsblocker.core.model.LockSettings
import com.nakibul.hassan.reelsblocker.core.model.Schedule
import com.nakibul.hassan.reelsblocker.core.testing.FakePinRepository
import com.nakibul.hassan.reelsblocker.core.testing.FakePolicyRepository
import com.nakibul.hassan.reelsblocker.core.testing.FakeTimeSource
import com.nakibul.hassan.reelsblocker.core.testing.MainDispatcherRule
import java.time.DayOfWeek
import java.time.Duration
import java.time.LocalTime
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
class ScheduleTest {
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
        ScheduleViewModel(
            ObservePolicyUseCase(policies),
            SetSchedulesUseCase(GuardedPolicyUpdate(policies, guard, session)),
            PinGate(VerifyPinUseCase(pins, clock, session))
        )
    }

    private fun TestScope.subscribe() {
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
    }

    private val ui get() = viewModel.uiState.value

    @Test
    fun addEditAndDeleteWindows() =
        runTest {
            subscribe()
            viewModel.onEvent(ScheduleEvent.Add)
            viewModel.onEvent(ScheduleEvent.ToggleDay(DayOfWeek.SATURDAY))
            viewModel.onEvent(ScheduleEvent.Pick(TimeField.Start))
            viewModel.onEvent(ScheduleEvent.SetTime(LocalTime.of(8, 30)))
            viewModel.onEvent(ScheduleEvent.Pick(TimeField.End))
            viewModel.onEvent(ScheduleEvent.SetTime(LocalTime.of(18, 0)))
            assertNull(ui.picking)
            viewModel.onEvent(ScheduleEvent.Save)
            val first = policies.policy.value.schedules.single()
            assertEquals(ScheduleDraft.WEEKDAYS + DayOfWeek.SATURDAY, first.days)
            assertEquals(LocalTime.of(8, 30), first.start)

            viewModel.onEvent(ScheduleEvent.Edit(0))
            viewModel.onEvent(ScheduleEvent.SetAllDay(true))
            viewModel.onEvent(ScheduleEvent.Save)
            assertTrue(policies.policy.value.schedules.single().isAllDay)

            viewModel.onEvent(ScheduleEvent.Add)
            DayOfWeek.entries.forEach {
                if (it in
                    ScheduleDraft.WEEKDAYS
                ) {
                    viewModel.onEvent(ScheduleEvent.ToggleDay(it))
                }
            }
            assertFalse(ui.draft!!.isValid)
            viewModel.onEvent(ScheduleEvent.Save) // invalid: ignored
            viewModel.onEvent(ScheduleEvent.CancelDraft)
            assertNull(ui.draft)
            viewModel.onEvent(ScheduleEvent.Edit(5)) // out of range: ignored
            assertNull(ui.draft)

            viewModel.onEvent(ScheduleEvent.Delete(0))
            assertTrue(policies.policy.value.schedules.isEmpty())
        }

    @Test
    fun changesWhileProtectedNeedThePinAndCommitmentBlocksThem() =
        runTest {
            pins.store("2468")
            policies.update { it.copy(enabled = true, lock = LockSettings(authRequired = true)) }
            subscribe()
            viewModel.onEvent(ScheduleEvent.Add)
            viewModel.onEvent(ScheduleEvent.Save)
            assertTrue(ui.pinPrompt.visible)
            viewModel.onEvent(ScheduleEvent.SubmitPin("2468"))
            assertEquals(1, policies.policy.value.schedules.size)

            policies.update { it.copy(lock = it.lock.copy(commitment = clock.deadlineAfter(Duration.ofHours(1)))) }
            viewModel.onEvent(ScheduleEvent.Delete(0))
            assertTrue(ui.commitmentBlocked)
            viewModel.onEvent(ScheduleEvent.MessageShown)
            assertFalse(ui.commitmentBlocked)
            viewModel.onEvent(ScheduleEvent.DismissPin)
        }

    @Test
    fun screenShowsWindowsAndEditor() {
        val events = mutableListOf<ScheduleEvent>()
        val overnight = Schedule(DayOfWeek.entries.toSet(), LocalTime.of(22, 0), LocalTime.of(7, 0))
        compose.setContent {
            ReelsTheme {
                ScheduleScreen(
                    ScheduleUiState(loading = false, schedules = listOf(overnight), draft = ScheduleDraft(index = 0)),
                    onEvent = { events += it },
                    onBack = {}
                )
            }
        }
        compose.onNodeWithText("Ends the next day").assertIsDisplayed()
        compose.onNodeWithText("Blocking window").assertIsDisplayed()
        compose.onNodeWithText("Starts").performClick()
        compose.onNodeWithText("Save").performClick()
        compose.onNodeWithText("Cancel").performClick()
        assertEquals(listOf(ScheduleEvent.Pick(TimeField.Start), ScheduleEvent.Save, ScheduleEvent.CancelDraft), events)
    }

    @Test
    fun emptyScreenOffersToAddAndDeletes() {
        val events = mutableListOf<ScheduleEvent>()
        compose.setContent {
            ReelsTheme {
                ScheduleScreen(
                    ScheduleUiState(
                        loading = false,
                        schedules = listOf(Schedule(ScheduleDraft.WEEKDAYS, LocalTime.of(9, 0), LocalTime.of(17, 0)))
                    ),
                    onEvent = { events += it },
                    onBack = {}
                )
            }
        }
        compose.onNodeWithText("Weekdays").assertIsDisplayed()
        compose.onAllNodesWithContentDescription("Delete window").onFirst().performClick()
        compose.onNodeWithText("Add a window").performClick()
        assertEquals(listOf(ScheduleEvent.Delete(0), ScheduleEvent.Add), events)
    }
}
