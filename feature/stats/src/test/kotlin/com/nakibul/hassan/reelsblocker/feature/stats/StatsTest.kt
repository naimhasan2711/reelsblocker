package com.nakibul.hassan.reelsblocker.feature.stats

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nakibul.hassan.reelsblocker.core.designsystem.theme.ReelsTheme
import com.nakibul.hassan.reelsblocker.core.domain.usecase.ObserveStatsUseCase
import com.nakibul.hassan.reelsblocker.core.model.DailyStats
import com.nakibul.hassan.reelsblocker.core.model.PlatformShare
import com.nakibul.hassan.reelsblocker.core.model.StatsSummary
import com.nakibul.hassan.reelsblocker.core.testing.FakePolicyRepository
import com.nakibul.hassan.reelsblocker.core.testing.FakeStatsRepository
import com.nakibul.hassan.reelsblocker.core.testing.FakeTimeSource
import com.nakibul.hassan.reelsblocker.core.testing.MainDispatcherRule
import java.time.Duration
import java.time.LocalDate
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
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
class StatsTest {
    @get:Rule(order = 0)
    val main = MainDispatcherRule()

    @get:Rule(order = 1)
    val compose = createComposeRule()

    private val today = LocalDate.of(2026, 1, 5)
    private val stats = FakeStatsRepository()

    @Test
    fun rangeAndSelectionDriveTheSummary() =
        runTest {
            stats.put(DailyStats(today, shortsWatched = 3), DailyStats(today.minusDays(20), shortsWatched = 9))
            val viewModel = StatsViewModel(ObserveStatsUseCase(stats, FakePolicyRepository(), FakeTimeSource()))
            backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
            assertEquals(7, viewModel.uiState.value.summary!!.days.size)
            assertEquals(3, viewModel.uiState.value.summary!!.totalWatched)
            viewModel.onEvent(StatsEvent.SelectDay(6))
            assertEquals(6, viewModel.uiState.value.selected)
            viewModel.onEvent(StatsEvent.SelectDay(6))
            assertNull(viewModel.uiState.value.selected)
            viewModel.onEvent(StatsEvent.SelectDay(2))
            viewModel.onEvent(StatsEvent.SelectRange(StatsRange.Month))
            assertNull(viewModel.uiState.value.selected)
            assertEquals(12, viewModel.uiState.value.summary!!.totalWatched)
            assertFalse(viewModel.uiState.value.isEmpty)
        }

    @Test
    fun screenShowsTotalsStreakAndChart() {
        val events = mutableListOf<StatsEvent>()
        val days = (6 downTo 0).map { DailyStats(today.minusDays(it.toLong()), shortsWatched = it + 1) }
        compose.setContent {
            ReelsTheme {
                StatsScreen(
                    StatsUiState(
                        false,
                        summary = StatsSummary(days, 28, Duration.ofMinutes(95), 12, 2, streakDays = 3),
                        selected = 6
                    ),
                    onEvent = { events += it }
                )
            }
        }
        compose.onNodeWithText("3-day streak").assertIsDisplayed()
        compose.onNodeWithText("1 h 35 min").assertIsDisplayed()
        // The selected bar is named by its full date, not the (often empty) axis label.
        compose.onNodeWithText(": 1 watched", substring = true).assertIsDisplayed()
        // YouTube-only history: no per-app split.
        compose.onNodeWithText("YouTube", substring = true).assertDoesNotExist()
        compose.onNodeWithText("30 days").performClick()
        compose.onNodeWithText("Fri").performClick()
        assertTrue(StatsEvent.SelectRange(StatsRange.Month) in events)
        assertTrue(events.any { it is StatsEvent.SelectDay })
    }

    @Test
    fun totalsShowTheYouTubeAndInstagramSplit() {
        val days = (6 downTo 0).map { DailyStats(today.minusDays(it.toLong()), shortsWatched = 2) }
        val instagram = PlatformShare(watched = 5, watchTime = Duration.ofMinutes(20), blocked = 4)
        compose.setContent {
            ReelsTheme {
                StatsScreen(
                    StatsUiState(
                        false,
                        summary = StatsSummary(days, 14, Duration.ofMinutes(50), 10, 0, 1, instagram),
                        selected = null
                    ),
                    onEvent = {}
                )
            }
        }
        compose.onNodeWithText("YouTube 9\nInstagram 5").assertIsDisplayed()
        compose.onNodeWithText("YouTube 30 min\nInstagram 20 min").assertIsDisplayed()
        compose.onNodeWithText("YouTube 6\nInstagram 4").assertIsDisplayed()
    }

    @Test
    fun emptyAndMonthViews() {
        val month = (29 downTo 0).map { DailyStats(today.minusDays(it.toLong())) }
        compose.setContent {
            ReelsTheme {
                StatsScreen(
                    StatsUiState(
                        false,
                        StatsRange.Month,
                        StatsSummary(month, 0, Duration.ofMinutes(4), 0, 0, 0)
                    ),
                    onEvent = {
                    }
                )
            }
        }
        compose.onNodeWithText("No activity yet").assertIsDisplayed()
    }

    @Test
    fun blockedOnlyWeekExplainsTheEmptyChart() {
        val week = (6 downTo 0).map { DailyStats(today.minusDays(it.toLong()), shortsBlocked = 1) }
        compose.setContent {
            ReelsTheme {
                StatsScreen(StatsUiState(false, summary = StatsSummary(week, 0, Duration.ZERO, 7, 0, 7)), onEvent = {})
            }
        }
        // Nothing watched: the chart shows what was blocked instead of an empty box.
        compose.onNodeWithText("Shorts & Reels blocked per day").assertIsDisplayed()
        compose.onNodeWithText("No Shorts or Reels watched in this period. Nice.").assertDoesNotExist()
    }
}
