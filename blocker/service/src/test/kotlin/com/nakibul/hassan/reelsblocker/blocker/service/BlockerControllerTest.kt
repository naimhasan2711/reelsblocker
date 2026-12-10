package com.nakibul.hassan.reelsblocker.blocker.service

import com.nakibul.hassan.reelsblocker.blocker.engine.action.BlockAction
import com.nakibul.hassan.reelsblocker.blocker.engine.action.BlockDecision
import com.nakibul.hassan.reelsblocker.blocker.engine.action.BlockReason
import com.nakibul.hassan.reelsblocker.blocker.engine.rules.BundledRules
import com.nakibul.hassan.reelsblocker.blocker.engine.rules.DetectionRuleSet
import com.nakibul.hassan.reelsblocker.blocker.engine.rules.RuleSetSource
import com.nakibul.hassan.reelsblocker.blocker.engine.rules.TextSource
import com.nakibul.hassan.reelsblocker.blocker.engine.screen.EventKind
import com.nakibul.hassan.reelsblocker.blocker.engine.screen.ScreenQuery
import com.nakibul.hassan.reelsblocker.blocker.engine.screen.ScrollInfo
import com.nakibul.hassan.reelsblocker.blocker.service.health.ServiceHealthTracker
import com.nakibul.hassan.reelsblocker.blocker.service.screen.ClosableScreenQuery
import com.nakibul.hassan.reelsblocker.core.common.logging.NoOpLogger
import com.nakibul.hassan.reelsblocker.core.common.telemetry.HealthSignals
import com.nakibul.hassan.reelsblocker.core.domain.state.BlockingStateCalculator
import com.nakibul.hassan.reelsblocker.core.domain.time.TrustedClock
import com.nakibul.hassan.reelsblocker.core.domain.usage.UsageCounterReducer
import com.nakibul.hassan.reelsblocker.core.domain.usecase.CheckpointDeadlinesUseCase
import com.nakibul.hassan.reelsblocker.core.domain.usecase.ObserveBlockingStateUseCase
import com.nakibul.hassan.reelsblocker.core.domain.usecase.ObservePolicyUseCase
import com.nakibul.hassan.reelsblocker.core.domain.usecase.RecordStatsUseCase
import com.nakibul.hassan.reelsblocker.core.domain.usecase.RecordUsageEventUseCase
import com.nakibul.hassan.reelsblocker.core.model.BlockMode
import com.nakibul.hassan.reelsblocker.core.model.BlockingPolicy
import com.nakibul.hassan.reelsblocker.core.model.BlockingState
import com.nakibul.hassan.reelsblocker.core.model.ShortsPlatform
import com.nakibul.hassan.reelsblocker.core.testing.FakePolicyRepository
import com.nakibul.hassan.reelsblocker.core.testing.FakeStatsRepository
import com.nakibul.hassan.reelsblocker.core.testing.FakeTimeChangeSignal
import com.nakibul.hassan.reelsblocker.core.testing.FakeTimeSource
import com.nakibul.hassan.reelsblocker.core.testing.FakeUsageCounterRepository
import com.nakibul.hassan.reelsblocker.core.testing.fixtures.Fixture
import java.time.Duration
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class BlockerControllerTest {
    private val time = FakeTimeSource()
    private val clock = TrustedClock(time)
    private val reducer = UsageCounterReducer(clock)
    private val policies = FakePolicyRepository()
    private val counters = FakeUsageCounterRepository()
    private val timeChanges = FakeTimeChangeSignal()
    private val rules = MutableStateFlow(BundledRules.load())
    private val health = ServiceHealthTracker()
    private val stats = FakeStatsRepository()
    private val escalations = mutableListOf<String>()
    private val chrome = "com.android.chrome"
    private val youtube = "com.google.android.youtube"

    private class FakeHost : BlockerHost {
        var targets: Set<String> = emptySet()
        var screens: MutableMap<String, ScreenQuery> = mutableMapOf()
        val performed = mutableListOf<BlockDecision>()
        var opened = 0
        var closed = 0

        override fun setTargetPackages(packages: Set<String>) {
            targets = packages
        }

        override fun openScreen(packageName: String): ClosableScreenQuery? {
            val screen = screens[packageName] ?: return null
            opened++
            return object : ClosableScreenQuery, ScreenQuery by screen {
                override fun close() {
                    closed++
                }
            }
        }

        override fun perform(
            decision: BlockDecision,
            packageName: String,
            platform: com.nakibul.hassan.reelsblocker.core.model.ShortsPlatform?
        ) {
            performed += decision
        }
    }

    private val host = FakeHost()

    private fun TestScope.controller(): BlockerController {
        val evaluator = StandardTestDispatcher(testScheduler)
        return BlockerController(
            observeState = ObserveBlockingStateUseCase(
                policies,
                counters,
                timeChanges,
                BlockingStateCalculator(clock, reducer)
            ),
            observePolicy = ObservePolicyUseCase(policies),
            rules =
                object : RuleSetSource {
                    override val rules = this@BlockerControllerTest.rules
                },
            recordUsage = RecordUsageEventUseCase(policies, counters, reducer),
            recordStats = RecordStatsUseCase(stats, policies, time),
            checkpoint = CheckpointDeadlinesUseCase(policies, counters, clock),
            timeChanges = timeChanges,
            health = health,
            healthSignals =
                object : HealthSignals {
                    override fun detectionEscalated(
                        rulesVersion: Int,
                        targetPackage: String
                    ) {
                        escalations += targetPackage
                    }
                },
            time = time,
            logger = NoOpLogger,
            evaluator = evaluator
        )
    }

    private fun TestScope.pass(millis: Long) {
        time.advance(Duration.ofMillis(millis))
        advanceTimeBy(millis)
        runCurrent()
    }

    private fun chromeShort(id: String): ScreenQuery =
        object : ScreenQuery {
            override fun hasViewId(fullViewId: String) = false

            override fun readText(
                fullViewId: String,
                source: TextSource
            ) = if (fullViewId == "$chrome:id/url_bar") "m.youtube.com/shorts/$id" else null
        }

    private fun chromeUrl(url: String): ScreenQuery =
        object : ScreenQuery {
            override fun hasViewId(fullViewId: String) = false

            override fun readText(
                fullViewId: String,
                source: TextSource
            ) = if (fullViewId == "$chrome:id/url_bar") url else null
        }

    private fun BlockerController.windowChanged(pkg: String) = onEvent(RawEvent(pkg, EventKind.WINDOW_STATE_CHANGED))

    @Test
    fun `switched off, nothing is evaluated (criterion 4)`() =
        runTest {
            val controller = controller()
            controller.start(host)
            runCurrent()
            host.screens[youtube] = Fixture.YouTubeShortsTab1.screen()
            controller.windowChanged(youtube)
            runCurrent()
            assertEquals(0, host.opened)
            assertTrue(host.performed.isEmpty())
            assertEquals(rules.value.packages, host.targets)
            assertTrue(health.runtime.value.running)
            controller.stop()
        }

    @Test
    fun `block-all escalates BACK, BACK, HOME on a Short that won't close`() =
        runTest {
            policies.update { BlockingPolicy(enabled = true) }
            val controller = controller()
            controller.start(host)
            runCurrent()
            assertEquals(BlockingState.Active.AllShorts, controller.state)
            host.screens[youtube] = Fixture.YouTubeShortsSharedLink.screen()
            controller.windowChanged(youtube)
            runCurrent()
            assertEquals(listOf(BlockDecision(BlockAction.Back, BlockReason.ShortBlocked)), host.performed)
            pass(400)
            pass(400)
            pass(400)
            assertEquals(listOf(BlockAction.Back, BlockAction.Back, BlockAction.Home), host.performed.map { it.action })
            assertEquals(listOf(youtube), escalations)
            // One escalation episode is one blocked Short.
            assertEquals(1, stats.days.values.single().shortsBlocked)
            assertTrue(health.runtime.value.escalationFailures == 1)
            assertEquals(host.opened, host.closed)
            controller.stop()
        }

    @Test
    fun `normal videos and other apps are left alone (criterion 3)`() =
        runTest {
            policies.update { BlockingPolicy(enabled = true) }
            val controller = controller()
            controller.start(host)
            runCurrent()
            host.screens[youtube] = Fixture.YouTubeWatch.screen()
            controller.windowChanged(youtube)
            controller.windowChanged("com.whatsapp")
            runCurrent()
            assertTrue(host.performed.isEmpty())
            assertEquals(1, host.opened)
            controller.stop()
        }

    @Test
    fun `limit of 2 counts in storage and locks YouTube on the third Short (criteria 9, 10)`() =
        runTest {
            policies.update {
                BlockingPolicy(enabled = true, mode = BlockMode.ShortsLimit(limit = 2, minWatch = Duration.ZERO))
            }
            val controller = controller()
            controller.start(host)
            runCurrent()
            listOf("a", "b", "c").forEach { id ->
                pass(1_000)
                host.screens[chrome] = chromeShort(id)
                controller.windowChanged(chrome)
                runCurrent()
            }
            val counter = assertNotNullAndGet(counters.counter.value)
            assertEquals(2, counter.shortsCount)
            assertNotNull(counter.lock)
            assertEquals(BlockDecision(BlockAction.LockApp, BlockReason.LimitReached), host.performed.single())
            assertTrue(controller.state is BlockingState.LockedOut)
            val day = stats.days.values.single()
            assertEquals(2, day.shortsWatched)
            assertEquals(1, day.locks)
            controller.stop()
        }

    @Test
    fun `youtube and instagram count against their own limits`() =
        runTest {
            policies.update {
                BlockingPolicy(
                    enabled = true,
                    mode = BlockMode.ShortsLimit(limit = 2, minWatch = Duration.ZERO),
                    instagramMode = BlockMode.ShortsLimit(limit = 1, minWatch = Duration.ZERO)
                )
            }
            val controller = controller()
            controller.start(host)
            // Stop even when an assertion fails, or the state loop keeps the test scheduler busy forever.
            try {
                runCurrent()
                // The new page is on screen before time passes: Back worked, so a re-check of the previous
                // block sees the next page, not the blocked one.
                fun show(url: String) {
                    host.screens[chrome] = chromeUrl(url)
                    pass(1_000)
                    controller.windowChanged(chrome)
                    runCurrent()
                }
                listOf(
                    "m.youtube.com/shorts/a",
                    "www.instagram.com/reel/b/",
                    "www.instagram.com/reel/c/"
                ).forEach(::show)
                // Instagram's limit of 1 is used up by "b": "c" is closed and Instagram's Reels are locked.
                assertEquals(listOf(BlockDecision(BlockAction.Back, BlockReason.LimitReached)), host.performed)
                // YouTube has its own limit: "d" is not blocked by Instagram's lock.
                show("m.youtube.com/shorts/d")
                assertEquals(1, host.performed.size)
                assertTrue(controller.states.instagram is BlockingState.LockedOut)
                // YouTube has its own limit of 2: "d" is still allowed.
                val youtube = controller.states.youtube as BlockingState.Active.Counting
                assertEquals(2, youtube.count)
                val counter = assertNotNullAndGet(counters.counter.value)
                assertEquals(1, counter.instagram.shortsCount)
                val day = stats.days.values.single()
                assertEquals(3, day.shortsWatched)
                assertEquals(1, day.instagram.watched)
            } finally {
                controller.stop()
            }
        }

    @Test
    fun `a switched-off app is neither blocked nor watched`() =
        runTest {
            policies.update { BlockingPolicy(enabled = true, platforms = setOf(ShortsPlatform.YouTube)) }
            val controller = controller()
            controller.start(host)
            runCurrent()
            assertTrue("com.instagram.android" !in host.targets)
            assertTrue(chrome in host.targets)
            host.screens[chrome] = chromeUrl("www.instagram.com/reel/b/")
            controller.windowChanged(chrome)
            runCurrent()
            assertTrue(host.performed.isEmpty())
            // YouTube is still blocked in the same browser.
            pass(1_000)
            host.screens[chrome] = chromeShort("a")
            controller.windowChanged(chrome)
            runCurrent()
            assertEquals(BlockAction.Back, host.performed.single().action)
            // Switching Instagram back on starts watching its app again.
            policies.update { it.copy(platforms = ShortsPlatform.entries.toSet()) }
            runCurrent()
            assertTrue("com.instagram.android" in host.targets)
            controller.stop()
        }

    @Test
    fun `scroll events are forwarded only from feed containers, indices or not`() =
        runTest {
            policies.update { BlockingPolicy(enabled = true) }
            val controller = controller()
            controller.start(host)
            runCurrent()
            host.screens[youtube] = Fixture.YouTubeShortsTab1.screen()
            var sourceReads = 0
            val countingOther = {
                sourceReads++
                "$youtube:id/other"
            }
            controller.onEvent(
                RawEvent(youtube, EventKind.VIEW_SCROLLED, ScrollInfo(-1, -1, -1), sourceViewId = countingOther)
            )
            controller.onEvent(RawEvent(youtube, EventKind.VIEW_SCROLLED, scroll = null))
            runCurrent()
            assertEquals(0, host.opened)
            assertEquals(1, sourceReads)
            // YouTube 21.47 reports -1 indices from reel_player_underlay: still a swipe signal.
            controller.onEvent(
                RawEvent(youtube, EventKind.VIEW_SCROLLED, ScrollInfo(-1, -1, -1), sourceViewId = {
                    "$youtube:id/reel_player_underlay"
                })
            )
            runCurrent()
            assertEquals(1, host.opened)
            controller.stop()
        }

    @Test
    fun `facebook swipes are recognised by the scrolling view's class, not its id`() =
        runTest {
            policies.update { BlockingPolicy(enabled = true) }
            val controller = controller()
            controller.start(host)
            runCurrent()
            val facebook = "com.facebook.katana"
            host.screens[facebook] = Fixture.FacebookReelsTab.screen()
            // The tab pager scrolling is not a swipe to the next Reel.
            controller.onEvent(
                RawEvent(
                    facebook,
                    EventKind.VIEW_SCROLLED,
                    ScrollInfo(1, 1, 5),
                    className = "androidx.viewpager.widget.ViewPager"
                )
            )
            runCurrent()
            assertEquals(0, host.opened)
            controller.onEvent(
                RawEvent(
                    facebook,
                    EventKind.VIEW_SCROLLED,
                    ScrollInfo(1, 2, 4),
                    className = "androidx.recyclerview.widget.RecyclerView"
                )
            )
            runCurrent()
            assertEquals(1, host.opened)
            controller.stop()
        }

    @Test
    fun `missing window and throttled content events do nothing`() =
        runTest {
            policies.update { BlockingPolicy(enabled = true) }
            val controller = controller()
            controller.start(host)
            try {
                runCurrent()
                controller.windowChanged(youtube) // no window available
                runCurrent()
                assertEquals(0, host.opened)
                host.screens[youtube] = Fixture.YouTubeWatch.screen()
                // A window change restarts the 250 ms content throttle, so wait it out first.
                pass(300)
                controller.onEvent(RawEvent(youtube, EventKind.WINDOW_CONTENT_CHANGED))
                controller.onEvent(RawEvent(youtube, EventKind.WINDOW_CONTENT_CHANGED))
                runCurrent()
                assertEquals(1, host.opened)
            } finally {
                // The controller's checkpoint loop never ends on its own: always stop it, or a failed
                // assertion turns into a hung test run.
                controller.stop()
            }
        }

    @Test
    fun `new rules update target packages and reset failure count`() =
        runTest {
            val controller = controller()
            controller.start(host)
            runCurrent()
            health.onEscalationExhausted()
            val fewer: DetectionRuleSet = rules.value.copy(version = 2, targets = rules.value.targets.take(2))
            rules.value = fewer
            runCurrent()
            assertEquals(fewer.packages, host.targets)
            assertEquals(0, health.runtime.value.escalationFailures)
            controller.stop()
            assertFalse(health.runtime.value.running)
        }

    @Test
    fun `clock changes re-checkpoint stored deadlines`() =
        runTest {
            policies.update { BlockingPolicy(enabled = true, activation = clock.deadlineAfter(Duration.ofMinutes(30))) }
            val controller = controller()
            controller.start(host)
            runCurrent()
            time.reboot()
            timeChanges.emitChange()
            runCurrent()
            assertEquals(time.bootCount(), policies.policy.value.activation?.bootCount)
            controller.stop()
        }

    private fun <T> assertNotNullAndGet(value: T?): T {
        assertNotNull(value)
        return value!!
    }
}
