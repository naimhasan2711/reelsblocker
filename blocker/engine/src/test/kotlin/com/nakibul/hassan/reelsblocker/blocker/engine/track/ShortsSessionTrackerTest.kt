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

    @Test
    fun `weak fingerprints detect a change when no scroll info is available`() {
        feed(short(weak = 41))
        feed(short(weak = 41))
        feed(short(weak = 48))
        feed(short(weak = 41)) // weak can't de-duplicate: different Shorts may share a duration
        assertEquals(3, viewed)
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
