package com.nakibul.hassan.reelsblocker.blocker.engine.action

import com.nakibul.hassan.reelsblocker.blocker.engine.detect.Detection
import com.nakibul.hassan.reelsblocker.blocker.engine.screen.EventKind
import com.nakibul.hassan.reelsblocker.blocker.engine.screen.ScreenEvent
import com.nakibul.hassan.reelsblocker.core.model.BlockingState
import com.nakibul.hassan.reelsblocker.core.model.LimitAction
import com.nakibul.hassan.reelsblocker.core.model.ShortsPlatform
import java.time.Duration
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class ActionDeciderTest {
    private val yt = "com.google.android.youtube"
    private val decider = ActionDecider()
    private var now = Duration.ofSeconds(10)

    private val short = Detection(isShort = true, isYouTubeSurface = true, score = 1.0)
    private val video = Detection(isShort = false, isYouTubeSurface = true, score = 0.0)
    private val otherSite = Detection(isShort = false, isYouTubeSurface = false, score = 0.0)
    private val lockAll = BlockingState.LockedOut(Duration.ofHours(1), LimitAction.LockAllYouTube)
    private val shortsOnly = BlockingState.LockedOut(Duration.ofHours(1), LimitAction.BlockShortsOnly)

    private fun counting(
        onLimit: LimitAction = LimitAction.LockAllYouTube,
        atLimit: Boolean = true
    ) = BlockingState.Active.Counting(
        10,
        10,
        Duration.ZERO,
        onLimit,
        lockOnNextShort = atLimit,
        lockOnNextCount = false,
        warning = true
    )

    private fun decide(
        state: BlockingState,
        detection: Detection,
        limit: Boolean = false,
        pkg: String = yt
    ) = decider.decide(state, pkg, detection, limit, now)

    private fun after(ms: Long) {
        now = now.plusMillis(ms)
    }

    @Test
    fun `block-all escalates BACK, BACK, HOME, then stops with a health signal`() {
        val state = BlockingState.Active.AllShorts
        assertEquals(BlockDecision(BlockAction.Back, BlockReason.ShortBlocked), decide(state, short).decision)
        after(100)
        val waiting = decide(state, short)
        assertNull(waiting.decision)
        assertEquals(Duration.ofMillis(300), waiting.recheckIn)
        after(300)
        assertEquals(BlockAction.Back, decide(state, short).decision?.action)
        after(400)
        assertEquals(BlockAction.Home, decide(state, short).decision?.action)
        after(400)
        val exhausted = decide(state, short)
        assertNull(exhausted.decision)
        assertEquals(HealthEvent.EscalationExhausted(yt), exhausted.health)
        after(400)
        assertEquals(ActionDecider.Result(null), decide(state, short)) // stays quiet, no repeated signal
    }

    @Test
    fun `leaving Shorts ends the episode, a new one waits for the debounce`() {
        val state = BlockingState.Active.AllShorts
        decide(state, short)
        after(100)
        assertNull(decide(state, video).decision)
        after(100)
        val debounced = decide(state, short)
        assertNull(debounced.decision)
        assertEquals(Duration.ofMillis(600), debounced.recheckIn)
        after(600)
        assertEquals(BlockAction.Back, decide(state, short).decision?.action)
    }

    @Test
    fun `an exhausted episode times out so a later visit is blocked again`() {
        val state = BlockingState.Active.AllShorts
        repeat(4) {
            decide(state, short)
            after(400)
        }
        after(6_000)
        assertEquals(BlockAction.Back, decide(state, short).decision?.action)
    }

    @Test
    fun `lock-all-YouTube locks every YouTube surface up to three times per episode`() {
        assertEquals(BlockDecision(BlockAction.LockApp, BlockReason.LockedOut), decide(lockAll, video).decision)
        after(400)
        assertEquals(BlockAction.LockApp, decide(lockAll, video).decision?.action)
        after(400)
        assertEquals(BlockAction.LockApp, decide(lockAll, short).decision?.action)
        after(400)
        assertTrue(decide(lockAll, video).health is HealthEvent.EscalationExhausted)
        assertNull(decide(lockAll, otherSite, pkg = "com.android.chrome").decision)
    }

    @Test
    fun `block-only-Shorts lockout leaves normal videos alone`() {
        assertNull(decide(shortsOnly, video).decision)
        assertEquals(BlockDecision(BlockAction.Back, BlockReason.LockedOut), decide(shortsOnly, short).decision)
    }

    @Test
    fun `reaching the limit acts immediately with the configured action`() {
        assertNull(decide(counting(), short, limit = false).decision)
        assertEquals(
            BlockDecision(BlockAction.LockApp, BlockReason.LimitReached),
            decide(counting(), short, limit = true).decision
        )
        val other = ActionDecider()
        val result = other.decide(counting(LimitAction.BlockShortsOnly), yt, short, true, now)
        assertEquals(BlockDecision(BlockAction.Back, BlockReason.LimitReached), result.decision)
    }

    @Test
    fun `a stronger action replaces an ongoing episode without waiting`() {
        decide(BlockingState.Active.AllShorts, short)
        after(50)
        assertEquals(BlockAction.LockApp, decide(lockAll, short).decision?.action)
    }

    @Test
    fun `nothing happens when blocking isn't active`() {
        val inactive =
            listOf(
                BlockingState.Off,
                BlockingState.OutsideSchedule,
                BlockingState.Pending(Duration.ofMinutes(1)),
                BlockingState.Active.Allowance(Duration.ofMinutes(1), Duration.ofMinutes(5), warning = false),
                counting(atLimit = false)
            )
        inactive.forEach { assertNull(decide(it, short).decision, "$it") }
    }

    @Test
    fun `reset forgets episodes and debounce`() {
        decide(BlockingState.Active.AllShorts, short)
        decider.reset()
        after(10)
        assertEquals(BlockAction.Back, decide(BlockingState.Active.AllShorts, short).decision?.action)
    }

    @Test
    fun `throttle passes window and scroll events, limits content changes per package`() {
        val throttle = EventThrottle()
        fun event(
            kind: EventKind,
            ms: Long,
            pkg: String = yt
        ) = ScreenEvent(pkg, kind, Duration.ofMillis(ms))
        assertTrue(throttle.allow(event(EventKind.WINDOW_CONTENT_CHANGED, 0)))
        assertFalse(throttle.allow(event(EventKind.WINDOW_CONTENT_CHANGED, 100)))
        assertTrue(throttle.allow(event(EventKind.WINDOW_CONTENT_CHANGED, 100, pkg = "com.android.chrome")))
        assertTrue(throttle.allow(event(EventKind.VIEW_SCROLLED, 120)))
        assertTrue(throttle.allow(event(EventKind.RECHECK, 130)))
        assertTrue(throttle.allow(event(EventKind.WINDOW_CONTENT_CHANGED, 260)))
        assertTrue(throttle.allow(event(EventKind.WINDOW_STATE_CHANGED, 300)))
        assertFalse(throttle.allow(event(EventKind.WINDOW_CONTENT_CHANGED, 400)))
        throttle.reset()
        assertTrue(throttle.allow(event(EventKind.WINDOW_CONTENT_CHANGED, 401)))
    }

    @Test
    fun `instagram reels are closed with BACK but instagram itself is never locked`() {
        val ig = "com.instagram.android"
        val reel = Detection(isShort = true, isYouTubeSurface = false, score = 1.0, platform = ShortsPlatform.Instagram)
        val feed =
            Detection(isShort = false, isYouTubeSurface = false, score = 0.0, platform = ShortsPlatform.Instagram)
        // "Lock all of YouTube" is active: the feed stays usable, Reels are closed.
        assertNull(decide(lockAll, feed, pkg = ig).decision)
        assertEquals(BlockDecision(BlockAction.Back, BlockReason.LockedOut), decide(lockAll, reel, pkg = ig).decision)
        decider.reset()
        // Reaching the shared limit on a Reel closes it instead of locking Instagram.
        val limit = decide(counting(LimitAction.LockAllYouTube), reel, limit = true, pkg = ig).decision
        assertEquals(BlockDecision(BlockAction.Back, BlockReason.LimitReached), limit)
    }

    @Test
    fun `late events on a slow phone give BACK longer before escalating (ADR-071)`() {
        val state = BlockingState.Active.AllShorts
        // The first event arrived 900 ms late: wait 1.8 s for BACK to work, not 0.4 s.
        val first = decider.decide(state, yt, short, false, now, lag = Duration.ofMillis(900))
        assertEquals(BlockAction.Back, first.decision?.action)
        assertEquals(Duration.ofMillis(1_800), first.recheckIn)
        after(600)
        // Stale events still show the Short (they predate BACK): no second BACK, no HOME.
        assertNull(decider.decide(state, yt, short, false, now, lag = Duration.ofMillis(500)).decision)
        after(1_200)
        // Still a Short 1.8 s later: BACK really failed, so escalation goes on.
        assertEquals(BlockAction.Back, decide(state, short).decision?.action)
    }

    @Test
    fun `the wait for a late event is capped at two seconds`() {
        val first = decider.decide(BlockingState.Active.AllShorts, yt, short, false, now, lag = Duration.ofSeconds(5))
        assertEquals(Duration.ofSeconds(2), first.recheckIn)
    }
}
