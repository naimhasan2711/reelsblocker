package com.nakibul.hassan.reelsblocker.blocker.engine.track

import com.nakibul.hassan.reelsblocker.blocker.engine.detect.Detection
import com.nakibul.hassan.reelsblocker.blocker.engine.detect.Fingerprint
import com.nakibul.hassan.reelsblocker.blocker.engine.rules.FingerprintStrength
import com.nakibul.hassan.reelsblocker.blocker.engine.screen.ScrollInfo
import java.time.Duration
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** Time-sequenced counting scenarios (brief §5.5, acceptance criterion 9). */
class ShortsSessionTrackerTest {
    private val yt = "com.google.android.youtube"
    private val chrome = "com.android.chrome"
    private val tracker = ShortsSessionTracker()
    private var now = Duration.ofSeconds(100)
    private val events = mutableListOf<TrackerEvent>()

    private val notShort = Detection(isShort = false, isYouTubeSurface = true, score = 0.0)

    private fun short(
        weak: Long? = null,
        strong: Long? = null,
        expected: Boolean = weak != null
    ) = Detection(
        isShort = true,
        isYouTubeSurface = true,
        score = 1.0,
        fingerprint =
            weak?.let { Fingerprint(it, FingerprintStrength.WEAK) }
                ?: strong?.let { Fingerprint(it, FingerprintStrength.STRONG) },
        fingerprintExpected = expected
    )

    private fun feed(
        detection: Detection,
        scroll: ScrollInfo? = null,
        pkg: String = yt,
        minWatch: Duration = Duration.ZERO
    ) {
        events += tracker.onDetection(pkg, detection, scroll, now, minWatch)
    }

    private fun pass(seconds: Long) {
        now = now.plusSeconds(seconds)
    }

    private fun settled(index: Int) = ScrollInfo(index, index, 100)

    private fun moving(index: Int) = ScrollInfo(index, index + 1, 100)

    private val viewed get() = events.count { it == TrackerEvent.ShortViewed }
    private val unseen get() = events.count { it == TrackerEvent.UnseenShortShown }

    @Test
    fun `open Shorts, swipe 3, swipe back 1, swipe 2 counts exactly 6`() {
        feed(short()) // Short #0 opens
        listOf(1, 2, 3).forEach {
            pass(3)
            feed(short(), moving(it - 1))
            feed(short(), settled(it))
        }
        pass(3)
        feed(short(), settled(2)) // back to an already counted Short
        listOf(3, 4, 5).forEach {
            pass(3)
            feed(short(), settled(it))
        }
        // #0..#5 = 6 distinct Shorts; revisiting #2 and #3 doesn't count again.
        assertEquals(6, viewed)
        assertEquals(6, unseen)
    }

    @Test
    fun `swiping back to the very first Short of a visit doesn't count it twice`() {
        feed(short())
        pass(3)
        feed(short(), settled(1))
        pass(3)
        feed(short(), settled(0))
        assertEquals(2, viewed)
    }

    @Test
    fun `dwell rule counts only Shorts kept on screen long enough`() {
        val minWatch = Duration.ofSeconds(2)
        feed(short(), minWatch = minWatch)
        assertEquals(0, viewed)
        assertEquals(Duration.ofSeconds(2), tracker.nextCheckIn(now, minWatch))
        pass(1)
        feed(short(), settled(1), minWatch = minWatch) // skipped #0 after 1 s
        pass(2)
        feed(short(), minWatch = minWatch) // still on #1 after 2 s: counted
        assertEquals(1, viewed)
        assertNull(tracker.nextCheckIn(now, minWatch))
        pass(5)
        assertEquals(
            Duration.ZERO,
            ShortsSessionTracker().let { fresh ->
                fresh.onDetection(yt, short(), null, now, minWatch)
                fresh.nextCheckIn(now.plusSeconds(5), minWatch)
            }
        )
    }

    @Test
    fun `browser Shorts are de-duplicated across visits by their ID hash`() {
        feed(short(strong = 1), pkg = chrome)
        feed(short(strong = 2), pkg = chrome)
        feed(notShort, pkg = chrome) // leave
        feed(short(strong = 1), pkg = chrome) // come back to an old one
        feed(short(strong = 3), pkg = chrome)
        assertEquals(3, viewed)
        assertEquals(3, unseen)
    }

    @Test
    fun `the session LRU forgets the oldest Shorts`() {
        val small = ShortsSessionTracker(lruCapacity = 2)
        var count = 0
        listOf(1L, 2L, 3L, 1L).forEach {
            count +=
                small.onDetection(chrome, short(strong = it), null, now, Duration.ZERO).count { e ->
                    e ==
                        TrackerEvent.ShortViewed
                }
        }
        assertEquals(4, count) // 1 was evicted by 3, so it counts again
    }

    /** YouTube 21.47 on a real device: scroll events carry no indices (-1). */
    private val swipe = ScrollInfo(-1, -1, -1)

    /** One swipe in the app: a burst of index-less scroll events, then the next Short's time bar. */
    private fun swipeTo(weak: Long?) {
        pass(3)
        feed(short(weak = 41).copy(fingerprint = null), swipe) // burst start; time bar not yet visible
        feed(short(weak = weak, expected = true))
    }

    @Test
    fun `device scenario without indices - forward 2, back 1, forward 1, forward to a new Short`() {
        feed(short(weak = 48)) // #0
        swipeTo(41) // #1
        swipeTo(59) // #2
        assertEquals(3, viewed)
        swipeTo(41) // back to #1
        swipeTo(59) // forward to #2 again
        assertEquals(3, viewed)
        assertEquals(3, unseen)
        swipeTo(30) // #3: new
        assertEquals(4, unseen)
        assertEquals(4, viewed)
    }

    @Test
    fun `back to the first Short and back again`() {
        feed(short(weak = 48))
        swipeTo(41)
        swipeTo(48) // back to #0
        swipeTo(41) // forward revisit #1
        assertEquals(2, viewed)
        assertEquals(2, unseen)
    }

    @Test
    fun `fingerprint changes without a swipe are flicker, not new Shorts`() {
        feed(short(weak = 41))
        pass(1)
        feed(short(weak = 48)) // no scroll event
        feed(short(weak = 41))
        assertEquals(1, viewed)
    }

    @Test
    fun `a swipe expires when no fingerprint follows in time`() {
        feed(short(weak = 41))
        feed(short(weak = 41), swipe)
        pass(3) // past the swipe window
        feed(short(weak = 48))
        assertEquals(1, viewed)
    }

    @Test
    fun `the next Reel by the same author counts once the swipe window passes`() {
        feed(short(weak = 41))
        pass(3)
        feed(short(weak = 41), swipe) // swiped, but the fingerprint (author) is unchanged
        pass(1)
        feed(short(weak = 41)) // still inside the window: maybe the old Reel redrawing
        assertEquals(1, unseen)
        pass(2)
        feed(short(weak = 41)) // window passed with no change: a new Reel by the same author
        assertEquals(2, unseen)
        assertEquals(2, viewed)
        pass(3)
        feed(short(weak = 41)) // no swipe since: the same Reel playing on
        assertEquals(2, unseen)
    }

    @Test
    fun `a late first time bar is adopted, and an ad without one is skipped`() {
        feed(short(weak = null, expected = true)) // time bar not visible yet
        feed(short(weak = 41, expected = true)) // adopted for the same Short
        swipeTo(null) // ad Short: never readable, not a move
        swipeTo(48) // next real Short after the ad
        swipeTo(41) // back (over the ad) to the first Short
        assertEquals(2, viewed)
    }

    @Test
    fun `the tail of a swipe burst doesn't re-arm another move`() {
        feed(short(weak = 41))
        swipeTo(48)
        feed(short(weak = 48), swipe) // late scroll event of the same burst
        feed(short(weak = 41)) // flicker right after
        assertEquals(2, viewed)
    }

    @Test
    fun `a new Short after going back discards the stale forward history`() {
        feed(short(weak = 10))
        swipeTo(20)
        swipeTo(30)
        swipeTo(20) // back
        swipeTo(40) // YouTube refreshed the feed: a different next Short
        swipeTo(20) // back to #1
        swipeTo(40) // forward revisit of the new #2
        assertEquals(4, viewed)
    }

    @Test
    fun `once index info exists, weak fingerprint changes are ignored`() {
        feed(short(weak = 41))
        feed(short(weak = 41), settled(1))
        feed(short(weak = 59)) // late time-bar update of Short #1, not a new Short
        assertEquals(2, viewed)
    }

    @Test
    fun `missing fingerprint falls back to scroll and raises one health signal per visit`() {
        feed(short(expected = true))
        feed(short(expected = true), settled(1))
        assertEquals(1, events.count { it == TrackerEvent.FingerprintUnavailable })
        assertEquals(2, viewed)
        feed(notShort)
        feed(short(expected = true))
        assertEquals(2, events.count { it == TrackerEvent.FingerprintUnavailable })
    }

    @Test
    fun `stray top-of-feed scroll on entry is the same Short`() {
        feed(short())
        feed(short(), settled(0))
        assertEquals(1, viewed)
    }

    @Test
    fun `switching apps starts a new visit`() {
        feed(short(), settled(3))
        feed(short(strong = 9), pkg = chrome)
        assertEquals(2, viewed)
    }

    @Test
    fun `watch time accumulates with gaps capped and flushes on exit`() {
        feed(short())
        pass(3)
        feed(short())
        pass(60) // the screen went quiet: only 10 s are credited
        feed(short())
        val flushed = events.filterIsInstance<TrackerEvent.WatchTime>()
        assertEquals(listOf(Duration.ofSeconds(13)), flushed.map { it.duration })
        pass(2)
        feed(short())
        events += tracker.leave()
        assertEquals(Duration.ofSeconds(2), events.filterIsInstance<TrackerEvent.WatchTime>().last().duration)
        assertTrue(tracker.leave().isEmpty())
    }

    @Test
    fun `time going backwards adds no watch time`() {
        feed(short())
        now = now.minusSeconds(5)
        feed(short())
        events += tracker.leave()
        assertTrue(events.none { it is TrackerEvent.WatchTime })
    }

    @Test
    fun `reset clears the session memory`() {
        feed(short(strong = 1), pkg = chrome)
        tracker.reset()
        feed(short(strong = 1), pkg = chrome)
        assertEquals(2, viewed)
        assertNull(ShortsSessionTracker().nextCheckIn(now, Duration.ZERO))
    }

    @Test
    fun `not-Short detections outside a visit produce nothing`() {
        feed(notShort)
        assertTrue(events.isEmpty())
    }

    @Test
    fun `scroll info settles only on a single item`() {
        assertTrue(settled(4).isSettled)
        assertTrue(!moving(4).isSettled)
        assertTrue(!ScrollInfo(-1, -1, 0).isSettled)
    }
}
