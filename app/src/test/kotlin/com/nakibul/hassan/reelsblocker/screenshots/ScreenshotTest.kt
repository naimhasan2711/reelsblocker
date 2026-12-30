package com.nakibul.hassan.reelsblocker.screenshots

import androidx.compose.runtime.Composable
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.nakibul.hassan.reelsblocker.blocker.service.overlay.BlockedOverlayContent
import com.nakibul.hassan.reelsblocker.blocker.service.overlay.LockInfo
import com.nakibul.hassan.reelsblocker.core.designsystem.theme.ReelsTheme
import com.nakibul.hassan.reelsblocker.core.model.BlockMode
import com.nakibul.hassan.reelsblocker.core.model.BlockingPolicy
import com.nakibul.hassan.reelsblocker.core.model.BlockingState
import com.nakibul.hassan.reelsblocker.core.model.DailyStats
import com.nakibul.hassan.reelsblocker.core.model.LimitAction
import com.nakibul.hassan.reelsblocker.core.model.ProtectionHealth
import com.nakibul.hassan.reelsblocker.core.model.Schedule
import com.nakibul.hassan.reelsblocker.core.model.StatsSummary
import com.nakibul.hassan.reelsblocker.feature.home.HomeScreen
import com.nakibul.hassan.reelsblocker.feature.home.HomeUiState
import com.nakibul.hassan.reelsblocker.feature.lock.LockScreen
import com.nakibul.hassan.reelsblocker.feature.lock.LockUiState
import com.nakibul.hassan.reelsblocker.feature.onboarding.OnboardingPage
import com.nakibul.hassan.reelsblocker.feature.onboarding.OnboardingScreen
import com.nakibul.hassan.reelsblocker.feature.onboarding.OnboardingUiState
import com.nakibul.hassan.reelsblocker.feature.schedule.ScheduleDraft
import com.nakibul.hassan.reelsblocker.feature.schedule.ScheduleScreen
import com.nakibul.hassan.reelsblocker.feature.schedule.ScheduleUiState
import com.nakibul.hassan.reelsblocker.feature.settings.DeviceInfo
import com.nakibul.hassan.reelsblocker.feature.settings.SettingsScreen
import com.nakibul.hassan.reelsblocker.feature.settings.SettingsUiState
import com.nakibul.hassan.reelsblocker.feature.settings.channels.BlockedChannelsScreen
import com.nakibul.hassan.reelsblocker.feature.settings.channels.BlockedChannelsUiState
import com.nakibul.hassan.reelsblocker.feature.stats.StatsScreen
import com.nakibul.hassan.reelsblocker.feature.stats.StatsUiState
import com.nakibul.hassan.reelsblocker.navigation.ReelsFrame
import com.nakibul.hassan.reelsblocker.navigation.TopLevel
import java.time.DayOfWeek
import java.time.Duration
import java.time.LocalDate
import java.time.LocalTime
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Screenshot tests (Roborazzi). `./gradlew recordRoborazziDebug` writes the goldens to
 * `app/src/test/screenshots`; `./gradlew verifyRoborazziDebug` compares against them. A plain
 * `test` run renders every screen as a smoke test (no comparison), so CI on another OS can't flake
 * on font antialiasing. Clocks are frozen so countdowns don't change between runs.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = PHONE)
abstract class ScreenshotTest {
    @get:Rule
    val compose = createComposeRule()

    protected fun shot(
        name: String,
        dark: Boolean = true,
        solidBars: Boolean = false,
        content: @Composable () -> Unit
    ) {
        compose.mainClock.autoAdvance = false
        compose.setContent { ReelsTheme(darkTheme = dark, reduceTransparency = solidBars) { content() } }
        compose.mainClock.advanceTimeBy(SETTLE_MS)
        compose.onRoot().captureRoboImage("src/test/screenshots/$name.png")
    }

    @Composable
    protected fun HomeFramed(state: HomeUiState = LIMIT) = ReelsFrame(TopLevel.Home, {}) { HomeScreen(state, {}, it) }

    @Composable
    protected fun SettingsFramed() =
        ReelsFrame(TopLevel.Settings, {}) {
            SettingsScreen(
                state =
                    SettingsUiState(
                        pinSet = true,
                        health = ProtectionHealth(
                            serviceEnabled = true,
                            serviceRunning = true,
                            batteryRestricted = true
                        )
                    ),
                device = DeviceInfo("0.4.0", "vivo", notificationsEnabled = true, supportsDynamicColor = true),
                onEvent = {},
                onOpenSchedules = {},
                onOpenLock = {},
                onOpenBattery = {},
                onOpenNotifications = {},
                licenseText = { "" },
                modifier = it
            )
        }

    @Composable
    protected fun Overlay() = BlockedOverlayContent(lockInfo = {
        LockInfo(Duration.ofMinutes(83), lockAllYouTube = true)
    }, onClose = {})

    protected companion object {
        const val SETTLE_MS = 2_000L
        val HEALTHY = ProtectionHealth(serviceEnabled = true, serviceRunning = true)
        val LIMIT =
            HomeUiState(
                loading = false,
                state = BlockingState.Active.Counting(
                    7,
                    10,
                    Duration.ZERO,
                    LimitAction.LockAllYouTube,
                    false,
                    false,
                    true
                ),
                policy = BlockingPolicy(enabled = true, mode = BlockMode.ShortsLimit()),
                health = HEALTHY
            )
        val LOCKED = LIMIT.copy(state = BlockingState.LockedOut(Duration.ofMinutes(42), LimitAction.LockAllYouTube))
        private val today = LocalDate.of(2026, 12, 1)
        val STATS =
            StatsUiState(
                loading = false,
                summary =
                    StatsSummary(
                        days = listOf(12, 9, 7, 10, 4, 3, 2).mapIndexed { i, n ->
                            DailyStats(today.minusDays(6L - i), shortsWatched = n, shortsBlocked = 5)
                        },
                        totalWatched = 47,
                        totalWatchTime = Duration.ofMinutes(83),
                        totalBlocked = 35,
                        totalLocks = 1,
                        streakDays = 4
                    ),
                selected = 6
            )
        val SCHEDULES =
            ScheduleUiState(
                loading = false,
                schedules =
                    listOf(
                        Schedule(ScheduleDraft.WEEKDAYS, LocalTime.of(9, 0), LocalTime.of(17, 0)),
                        Schedule(DayOfWeek.entries.toSet(), LocalTime.of(22, 0), LocalTime.of(7, 0))
                    )
            )
    }
}

/** Phone, dark and light. One class per group, so the groups run at the same time (see `maxParallelForks`). */
class PhoneScreenshotTest : ScreenshotTest() {
    @Test fun homeLimitDark() = shot("phone_home_limit_dark") { HomeFramed() }

    @Test fun homeLimitLight() = shot("phone_home_limit_light", dark = false) { HomeFramed() }

    @Test fun homeSolidBars() = shot("phone_home_limit_solid_bars_dark", solidBars = true) { HomeFramed() }

    @Test fun homeLocked() = shot("phone_home_locked_light", dark = false) { HomeFramed(LOCKED) }

    @Test fun stats() = shot("phone_stats_dark") { ReelsFrame(TopLevel.Stats, {}) { StatsScreen(STATS, {}, it) } }

    @Test fun settings() = shot("phone_settings_dark") { SettingsFramed() }

    @Test fun schedules() = shot("phone_schedules_light", dark = false) { ScheduleScreen(SCHEDULES, {}, {}) }

    @Test fun channels() =
        shot("phone_channels_dark") {
            BlockedChannelsScreen(
                BlockedChannelsUiState(listOf("Fixture Channel", "Morning Show", "Late Night Clips"), loading = false),
                {},
                {}
            )
        }

    @Test fun channelsEmpty() =
        shot("phone_channels_empty_light", dark = false) {
            BlockedChannelsScreen(BlockedChannelsUiState(loading = false), {}, {})
        }

    @Test fun lock() = shot("phone_lock_dark") { LockScreen(LockUiState(pinSet = true), {}, {}) }

    @Test fun onboardingWelcome() = shot("phone_onboarding_welcome_dark") {
        OnboardingScreen(OnboardingUiState(), {}, "vivo")
    }

    @Test fun overlay() = shot("phone_blocked_overlay_dark") { Overlay() }
}

/** 200 % font. */
class LargeFontScreenshotTest : ScreenshotTest() {
    @Config(fontScale = 2f)
    @Test
    fun homeLargeFont() = shot("font200_home_limit_dark") { HomeFramed() }

    @Config(fontScale = 2f)
    @Test
    fun statsLargeFont() = shot("font200_stats_dark") { ReelsFrame(TopLevel.Stats, {}) { StatsScreen(STATS, {}, it) } }

    @Config(fontScale = 2f)
    @Test
    fun settingsLargeFont() = shot("font200_settings_dark") { SettingsFramed() }

    @Config(fontScale = 2f)
    @Test
    fun lockLargeFont() = shot("font200_lock_dark") { LockScreen(LockUiState(pinSet = true), {}, {}) }

    @Config(fontScale = 2f)
    @Test
    fun onboardingLargeFont() =
        shot("font200_onboarding_mode_dark") {
            OnboardingScreen(OnboardingUiState(page = OnboardingPage.entries.lastIndex), {}, "vivo")
        }

    @Config(fontScale = 2f)
    @Test
    fun overlayLargeFont() = shot("font200_blocked_overlay_dark") { Overlay() }
}

/** Tablet and landscape. */
class WideScreenshotTest : ScreenshotTest() {
    @Config(qualifiers = TABLET)
    @Test
    fun tabletHome() = shot("tablet_home_limit_dark") { HomeFramed() }

    @Config(qualifiers = TABLET)
    @Test
    fun tabletStats() = shot("tablet_stats_light", dark = false) {
        ReelsFrame(TopLevel.Stats, {}) { StatsScreen(STATS, {}, it) }
    }

    @Config(qualifiers = TABLET)
    @Test
    fun tabletSettings() = shot("tablet_settings_dark") { SettingsFramed() }

    @Config(qualifiers = LANDSCAPE)
    @Test
    fun landscapeHome() = shot("landscape_home_limit_dark") { HomeFramed() }

    @Config(qualifiers = LANDSCAPE)
    @Test
    fun landscapeOverlay() = shot("landscape_blocked_overlay_dark") { Overlay() }
}

private const val PHONE = "w393dp-h851dp-xxhdpi"
private const val TABLET = "w1280dp-h800dp-xhdpi"
private const val LANDSCAPE = "w851dp-h393dp-xxhdpi"
