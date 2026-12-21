package com.nakibul.hassan.reelsblocker.blocker.engine

import com.nakibul.hassan.reelsblocker.blocker.engine.action.BlockAction
import com.nakibul.hassan.reelsblocker.blocker.engine.action.BlockDecision
import com.nakibul.hassan.reelsblocker.blocker.engine.action.BlockReason
import com.nakibul.hassan.reelsblocker.blocker.engine.action.HealthEvent
import com.nakibul.hassan.reelsblocker.blocker.engine.rules.BundledRules
import com.nakibul.hassan.reelsblocker.blocker.engine.screen.EventKind
import com.nakibul.hassan.reelsblocker.blocker.engine.screen.ScreenEvent
import com.nakibul.hassan.reelsblocker.blocker.engine.screen.ScreenQuery
import com.nakibul.hassan.reelsblocker.core.model.BlockingState
import com.nakibul.hassan.reelsblocker.core.model.LimitAction
import com.nakibul.hassan.reelsblocker.core.model.ShortsPlatform
import com.nakibul.hassan.reelsblocker.core.model.UsageEvent
import com.nakibul.hassan.reelsblocker.core.testing.FakeScreenQuery
import com.nakibul.hassan.reelsblocker.core.testing.fixtures.Fixture
import java.time.Duration
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class BlockerEngineTest {
    private val engine = BlockerEngine(BundledRules.load())
    private var now = Duration.ofSeconds(50)
    private val chrome = "com.android.chrome"

    private fun event(
        fixture: Fixture,
        kind: EventKind = EventKind.WINDOW_STATE_CHANGED
    ) = ScreenEvent(fixture.packageName, kind, now)

    private fun run(
        fixture: Fixture,
        state: BlockingState,
        kind: EventKind = EventKind.WINDOW_STATE_CHANGED
    ) = engine.onEvent(event(fixture, kind), fixture.screen(), state)

    private fun counting(
        count: Int,
        limit: Int = 10,
        onLimit: LimitAction = LimitAction.LockAllYouTube
    ) = BlockingState.Active.Counting(
        count = count,
        limit = limit,
        minWatch = Duration.ZERO,
        onLimit = onLimit,
        lockOnNextShort = count >= limit,
        lockOnNextCount = false,
        warning = limit - count <= 3
    )

    private fun chromeShort(id: String): ScreenQuery = FakeScreenQuery(
        texts = mapOf("$chrome:id/url_bar" to "m.youtube.com/shorts/$id")
    )

    @Test
    fun `switched off, pending or outside schedule does no screen work at all (criterion 4)`() {
        val query = FakeScreenQuery()
        listOf(BlockingState.Off, BlockingState.OutsideSchedule, BlockingState.Pending(Duration.ofMinutes(3))).forEach {
            assertEquals(
                EngineOutput.NONE,
                engine.onEvent(ScreenEvent(chrome, EventKind.WINDOW_STATE_CHANGED, now), query, it)
            )
        }
        assertEquals(0, query.lookups)
    }

    @Test
    fun `another app's lock still applies while youtube is outside its schedule`() {
        val states =
            com.nakibul.hassan.reelsblocker.core.model.BlockingStates(
                youtube = BlockingState.OutsideSchedule,
                instagram = BlockingState.OutsideSchedule,
                facebook = BlockingState.LockedOut(Duration.ofHours(1), LimitAction.LockAllYouTube),
                tiktok = BlockingState.Off
            )
        assertTrue(!states.isIdle)
        val fixture = Fixture.FacebookReelsTab
        val output = engine.onEvent(event(fixture), fixture.screen(), states)
        assertNotNull(output.decision)
    }

    @Test
    fun `block-all mode sends BACK on a real Shorts screen and ignores normal videos (criteria 1, 3)`() {
        val output = run(Fixture.YouTubeShortsTab1, BlockingState.Active.AllShorts)
        assertEquals(BlockDecision(BlockAction.Back, BlockReason.ShortBlocked), output.decision)
        assertEquals(Duration.ofMillis(400), output.recheckIn)
        assertNotNull(output.detection)

        now = now.plusSeconds(2)
        assertNull(run(Fixture.YouTubeWatch, BlockingState.Active.AllShorts).decision)
        assertNull(run(Fixture.ChromeWatch, BlockingState.Active.AllShorts).decision)
        assertNull(run(Fixture.ChromeYouTubeHome, BlockingState.Active.AllShorts).decision)
        now = now.plusSeconds(2)
        assertEquals(BlockAction.Back, run(Fixture.BraveShorts, BlockingState.Active.AllShorts).decision?.action)
    }

    @Test
    fun `non-target apps are ignored`() {
        val output = engine.onEvent(
            ScreenEvent("com.whatsapp", EventKind.WINDOW_STATE_CHANGED, now),
            FakeScreenQuery(),
            BlockingState.Active.AllShorts
        )
        assertEquals(EngineOutput.NONE, output)
    }

    @Test
    fun `throttled content events are dropped`() {
        run(Fixture.YouTubeWatch, BlockingState.Active.AllShorts, EventKind.WINDOW_CONTENT_CHANGED)
        now = now.plusMillis(100)
        assertEquals(
            EngineOutput.NONE,
            run(Fixture.YouTubeShortsTab1, BlockingState.Active.AllShorts, EventKind.WINDOW_CONTENT_CHANGED)
        )
    }

    @Test
    fun `limit of 10 allows exactly 10 different Shorts and locks on the 11th (criterion 9)`() {
        var count = 0
        var lastOutput: EngineOutput? = null
        for (i in 1..11) {
            now = now.plusSeconds(5)
            val state = counting(count)
            val output = engine.onEvent(
                ScreenEvent(chrome, EventKind.WINDOW_CONTENT_CHANGED, now),
                chromeShort("id$i"),
                state
            )
            count += output.usageEvents.count { it == UsageEvent.ShortViewed }
            lastOutput = output
            if (i <= 10) assertNull(output.decision, "Short $i must play")
        }
        assertEquals(10, count)
        val last = checkNotNull(lastOutput)
        assertTrue(UsageEvent.UnseenShortAtLimit in last.usageEvents)
        assertEquals(BlockDecision(BlockAction.LockApp, BlockReason.LimitReached), last.decision)
    }

    @Test
    fun `re-watching an already counted Short at the limit is allowed`() {
        val state = counting(0)
        engine.onEvent(ScreenEvent(chrome, EventKind.WINDOW_CONTENT_CHANGED, now), chromeShort("seen"), state)
        now = now.plusSeconds(5)
        engine.onEvent(
            ScreenEvent(chrome, EventKind.WINDOW_CONTENT_CHANGED, now),
            chromeShort("other"),
            counting(1, limit = 2)
        )
        now = now.plusSeconds(5)
        val back = engine.onEvent(
            ScreenEvent(chrome, EventKind.WINDOW_CONTENT_CHANGED, now),
            chromeShort("seen"),
            counting(2, limit = 2)
        )
        assertNull(back.decision)
        assertTrue(back.usageEvents.isEmpty())
    }

    @Test
    fun `lock-at-N locks as soon as the last Short is counted`() {
        val state = counting(
            4,
            limit = 5,
            onLimit = LimitAction.BlockShortsOnly
        ).copy(lockOnNextShort = false, lockOnNextCount = true)
        val output = engine.onEvent(
            ScreenEvent(chrome, EventKind.WINDOW_CONTENT_CHANGED, now),
            chromeShort("last"),
            state
        )
        assertEquals(listOf(UsageEvent.ShortViewed), output.usageEvents)
        assertEquals(BlockDecision(BlockAction.Back, BlockReason.LimitReached), output.decision)
    }

    @Test
    fun `dwell time schedules a recheck`() {
        val state = counting(0).copy(minWatch = Duration.ofSeconds(2))
        val output = run(Fixture.YouTubeShortsTab1, state)
        assertTrue(output.usageEvents.isEmpty())
        assertEquals(Duration.ofSeconds(2), output.recheckIn)
        now = now.plusSeconds(2)
        val recheck = run(Fixture.YouTubeShortsTab1, state, EventKind.RECHECK)
        assertEquals(listOf(UsageEvent.ShortViewed), recheck.usageEvents)
    }

    @Test
    fun `locked out of all YouTube locks even normal YouTube pages (criterion 10)`() {
        val locked = BlockingState.LockedOut(Duration.ofHours(1), LimitAction.LockAllYouTube)
        assertEquals(BlockAction.LockApp, run(Fixture.YouTubeWatch, locked).decision?.action)
        now = now.plusSeconds(10)
        assertEquals(BlockAction.LockApp, run(Fixture.ChromeYouTubeHome, locked).decision?.action)
        now = now.plusSeconds(10)
        val otherSite = FakeScreenQuery(texts = mapOf("$chrome:id/url_bar" to "news.example.com"))
        assertNull(engine.onEvent(ScreenEvent(chrome, EventKind.WINDOW_STATE_CHANGED, now), otherSite, locked).decision)
    }

    @Test
    fun `allowance mode reports watch time`() {
        val state = BlockingState.Active.Allowance(Duration.ofMinutes(5), Duration.ofMinutes(10), warning = false)
        run(Fixture.YouTubeShortsTab1, state)
        now = now.plusSeconds(6)
        val output = run(Fixture.YouTubeShortsTab1, state, EventKind.RECHECK)
        assertEquals(listOf(UsageEvent.WatchTime(Duration.ofSeconds(6))), output.usageEvents)
        assertNull(output.decision)
    }

    @Test
    fun `a Short playing untouched keeps being re-checked so its time counts`() {
        val state = BlockingState.Active.Allowance(Duration.ofMinutes(5), Duration.ofMinutes(10), warning = false)
        assertEquals(Duration.ofSeconds(5), run(Fixture.YouTubeShortsTab1, state).recheckIn)
        now = now.plusSeconds(5)
        val tick = run(Fixture.YouTubeShortsTab1, state, EventKind.RECHECK)
        assertEquals(listOf(UsageEvent.WatchTime(Duration.ofSeconds(5))), tick.usageEvents)
        assertEquals(Duration.ofSeconds(5), tick.recheckIn)
        // Off Shorts: no more ticks.
        now = now.plusSeconds(1)
        assertNull(run(Fixture.YouTubeWatch, state).recheckIn)
    }

    @Test
    fun `watch time is charged to the app that was left, not the one opened`() {
        val state = BlockingState.Active.Allowance(Duration.ofMinutes(5), Duration.ofMinutes(10), warning = false)
        run(Fixture.FacebookReelsTab, state)
        now = now.plusSeconds(3)
        val switched = run(Fixture.YouTubeShortsTab1, state)
        val watched = switched.usageEvents.indexOf(UsageEvent.WatchTime(Duration.ofSeconds(3)))
        assertTrue(watched >= 0)
        assertEquals(ShortsPlatform.Facebook, switched.usagePlatforms[watched])
    }

    @Test
    fun `a missing fingerprint raises a health signal`() {
        val output = run(Fixture.YouTubeShortsTab2NoTimeBar, counting(0))
        assertEquals(
            listOf(HealthEvent.FingerprintUnavailable(Fixture.YouTubeShortsTab2NoTimeBar.packageName)),
            output.health
        )
    }

    @Test
    fun `escalation exhaustion surfaces as a health event`() {
        val health = mutableListOf<HealthEvent>()
        repeat(4) {
            health += run(Fixture.YouTubeShortsTab1, BlockingState.Active.AllShorts, EventKind.RECHECK).health
            now = now.plusMillis(400)
        }
        assertEquals(listOf(HealthEvent.EscalationExhausted(Fixture.YouTubeShortsTab1.packageName)), health)
    }

    @Test
    fun `rules can be swapped and the session reset`() {
        val killed = BundledRules.load().copy(version = 2, disabledDetectors = setOf("app-screen"))
        engine.updateRules(killed)
        assertEquals(2, engine.ruleSet.version)
        assertEquals(EngineOutput.NONE, run(Fixture.YouTubeShortsTab1, BlockingState.Active.AllShorts))

        val state = counting(0)
        engine.onEvent(ScreenEvent(chrome, EventKind.WINDOW_CONTENT_CHANGED, now), chromeShort("x"), state)
        engine.reset()
        now = now.plusSeconds(5)
        val again = engine.onEvent(ScreenEvent(chrome, EventKind.WINDOW_CONTENT_CHANGED, now), chromeShort("x"), state)
        assertEquals(listOf(UsageEvent.ShortViewed), again.usageEvents)
    }

    @Test
    fun `facebook reels count once per swipe and the reel after the limit is closed without reopening`() {
        val facebook = "com.facebook.katana"
        val swipe = com.nakibul.hassan.reelsblocker.blocker.engine.screen.ScrollInfo(-1, -1, -1)
        fun reel(author: String) =
            FakeScreenQuery(visibleDescriptions = listOf("Reel", "Tap to show video controls", "View $author's reels"))
        var count = 0
        fun show(
            author: String,
            swiped: Boolean
        ): EngineOutput {
            // The swipe itself usually already shows the next Reel; a content change follows.
            val events =
                listOfNotNull(
                    if (swiped) ScreenEvent(facebook, EventKind.VIEW_SCROLLED, now.plusSeconds(4), swipe) else null,
                    ScreenEvent(facebook, EventKind.WINDOW_CONTENT_CHANGED, now.plusSeconds(5))
                )
            now = now.plusSeconds(5)
            val outputs = events.map { engine.onEvent(it, reel(author), counting(count, limit = 3)) }
            val usage = outputs.flatMap { it.usageEvents }
            count += usage.count { it == UsageEvent.ShortViewed }
            return EngineOutput(decision = outputs.firstNotNullOfOrNull { it.decision }, usageEvents = usage)
        }
        assertNull(show("Ann", swiped = false).decision)
        // A redraw without a swipe is the same Reel.
        assertNull(show("Ann", swiped = false).decision)
        assertEquals(1, count)
        assertNull(show("Bob", swiped = true).decision)
        assertNull(show("Cy", swiped = true).decision)
        assertEquals(3, count)
        // Limit used up: the next Reel is closed while the user stays in the viewer.
        val atLimit = show("Dee", swiped = true)
        assertTrue(UsageEvent.UnseenShortAtLimit in atLimit.usageEvents)
        assertEquals(BlockDecision(BlockAction.Back, BlockReason.LimitReached), atLimit.decision)
    }

    @Test
    fun `tiktok counts one video per feed swipe and closes the app at the limit`() {
        val tiktok = "com.zhiliaoapp.musically"
        val screen = FakeScreenQuery()
        var count = 0
        fun step(kind: EventKind): EngineOutput {
            now = now.plusSeconds(3)
            val scroll =
                if (kind == EventKind.VIEW_SCROLLED) {
                    com.nakibul.hassan.reelsblocker.blocker.engine.screen.ScrollInfo(-1, -1, -1)
                } else {
                    null
                }
            val output = engine.onEvent(ScreenEvent(tiktok, kind, now, scroll), screen, counting(count, limit = 2))
            count += output.usageEvents.count { it == UsageEvent.ShortViewed }
            return output
        }
        assertNull(step(EventKind.WINDOW_STATE_CHANGED).decision)
        assertNull(step(EventKind.WINDOW_CONTENT_CHANGED).decision)
        assertEquals(1, count)
        assertNull(step(EventKind.VIEW_SCROLLED).decision)
        assertEquals(2, count)
        val atLimit = step(EventKind.VIEW_SCROLLED)
        assertEquals(BlockDecision(BlockAction.Back, BlockReason.LimitReached), atLimit.decision)
    }

    @Test
    fun `a blocked channel's video gets BACK in every live mode, even with YouTube switched off (ADR-073)`() {
        engine.blockedChannels = listOf("fixture channel")
        val allowance = BlockingState.Active.Allowance(Duration.ofMinutes(10), Duration.ofMinutes(15), warning = false)
        val output =
            engine.onEvent(
                event(Fixture.YouTubeWatchChannel),
                Fixture.YouTubeWatchChannel.screen(),
                allowance,
                platforms = setOf(ShortsPlatform.Instagram)
            )
        assertEquals(BlockDecision(BlockAction.Back, BlockReason.ChannelBlocked), output.decision)
        assertTrue(output.usageEvents.isEmpty())

        now = now.plusSeconds(10)
        val page = run(Fixture.YouTubeChannelPage, BlockingState.Active.AllShorts)
        assertEquals(BlockDecision(BlockAction.Back, BlockReason.ChannelBlocked), page.decision)
    }

    @Test
    fun `blocked channels follow the master switch and schedules, and other videos play`() {
        engine.blockedChannels = listOf("Fixture Channel")
        assertNull(run(Fixture.YouTubeWatchChannel, BlockingState.OutsideSchedule).decision)
        assertNull(run(Fixture.YouTubeWatchChannel, BlockingState.Off).decision)

        engine.blockedChannels = listOf("Someone Else")
        assertNull(run(Fixture.YouTubeWatchChannel, BlockingState.Active.AllShorts).decision)
    }
}
