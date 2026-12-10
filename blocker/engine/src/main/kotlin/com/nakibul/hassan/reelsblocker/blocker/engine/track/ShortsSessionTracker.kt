package com.nakibul.hassan.reelsblocker.blocker.engine.track

import com.nakibul.hassan.reelsblocker.blocker.engine.detect.Detection
import com.nakibul.hassan.reelsblocker.blocker.engine.rules.FingerprintStrength
import com.nakibul.hassan.reelsblocker.blocker.engine.screen.ScrollInfo
import com.nakibul.hassan.reelsblocker.core.model.ShortsPlatform
import java.time.Duration

sealed interface TrackerEvent {
    /** A Short not counted before in this session is now on screen. */
    data object UnseenShortShown : TrackerEvent

    /** The current Short met the "counts as watched" rule (brief §5.5.4). */
    data object ShortViewed : TrackerEvent

    /**
     * Time spent on Shorts since the last flush (allowance mode), on [platform]: the app of the visit
     * it was spent in, which differs from the current screen's when leaving one app for another.
     */
    data class WatchTime(val duration: Duration, val platform: ShortsPlatform? = null) : TrackerEvent

    /** The rules define a fingerprint but it couldn't be read: layout probably changed (§5.5.7). */
    data object FingerprintUnavailable : TrackerEvent
}

/**
 * Infers "a new Short is on screen" and "a Short was watched" from successive detections
 * (brief §5.5, ADR-027, ADR-027a). Pure, single-threaded, memory-only.
 *
 * Identity, strongest first:
 * 1. STRONG fingerprint (browser `/shorts/<id>` hash): de-duplicated across the whole session via an
 *    LRU of [lruCapacity] salted hashes.
 * 2. Settled feed index (`fromIndex == toIndex`, when the app reports indices): de-duplicated within
 *    one visit to the Shorts feed.
 * 3. WEAK fingerprint (e.g. the Short's duration) + swipe navigation (YouTube 21.47 reports no
 *    indices): the paged feed moves exactly one item per swipe, so the visit is modelled as a list of
 *    weak fingerprints. A fingerprint change that follows a swipe moves one step: back when it equals
 *    the previous item, forward-revisit when it equals the next item, otherwise a new Short.
 *    Fingerprint changes without a recent swipe are ignored (time-bar flicker).
 * 4. Swipe only (TikTok, ADR-059): apps whose screens offer no fingerprint at all count each swipe
 *    of their feed as the next Short. Swiping back counts again; nothing better is available.
 */
class ShortsSessionTracker(
    private val lruCapacity: Int = DEFAULT_LRU_CAPACITY,
    private val maxGap: Duration = DEFAULT_MAX_GAP,
    private val flushEvery: Duration = DEFAULT_FLUSH,
    private val swipeWindow: Duration = DEFAULT_SWIPE_WINDOW
) {
    private data class Current(
        val strong: Long?,
        val index: Int?,
        val weak: Long?,
        val shownAt: Duration,
        val counted: Boolean
    )

    private var packageName: String? = null
    private var visitPlatform: ShortsPlatform? = null
    private var current: Current? = null

    // Settled-index navigation (apps that report scroll indices).
    private var visitUsesIndex = false
    private val visitCountedIndices = HashSet<Int>()

    // Weak-fingerprint navigation (apps that don't): the visit's feed as seen so far.
    private val visitFeed = mutableListOf<Long?>()
    private var feedPosition = 0
    private val countedPositions = HashSet<Int>()
    private var lastSwipeAt: Duration? = null
    private var lastMoveAt: Duration? = null

    /** A swipe after which the weak fingerprint stayed the same: maybe the next Reel by the same author. */
    private var sameAfterSwipeAt: Duration? = null

    private val countedStrong = LinkedHashSet<Long>()
    private var lastShortsAt: Duration? = null
    private var pendingWatch: Duration = Duration.ZERO
    private var fingerprintWarned = false

    fun onDetection(
        packageName: String,
        detection: Detection,
        scroll: ScrollInfo?,
        now: Duration,
        minWatch: Duration
    ): List<TrackerEvent> {
        val events = mutableListOf<TrackerEvent>()
        if (this.packageName != null && (this.packageName != packageName || !detection.isShort)) {
            // The Short stayed on screen until now: count that last stretch before leaving.
            accumulateWatch(now, events)
            exitVisit(events)
        }
        if (!detection.isShort) return events
        this.packageName = packageName
        visitPlatform = detection.platform

        accumulateWatch(now, events)
        if (detection.fingerprintExpected && detection.fingerprint == null && !fingerprintWarned) {
            fingerprintWarned = true
            events += TrackerEvent.FingerprintUnavailable
        }
        // A swipe produces a burst of scroll events; ignore the tail of the burst after a move.
        val sinceMove = lastMoveAt?.let { now.minus(it) }
        if (scroll != null && (sinceMove == null || sinceMove > SWIPE_DEBOUNCE)) lastSwipeAt = now
        val swiped = lastSwipeAt == now
        updateCurrent(detection, scroll?.takeIf { it.isSettled }?.fromIndex, now, events, swiped)
        checkDwell(now, minWatch, events)
        return events
    }

    private fun updateCurrent(
        detection: Detection,
        settled: Int?,
        now: Duration,
        events: MutableList<TrackerEvent>,
        swiped: Boolean
    ) {
        val strong = detection.fingerprint?.takeIf { it.strength == FingerprintStrength.STRONG }?.hash
        val weak = detection.fingerprint?.takeIf { it.strength == FingerprintStrength.WEAK }?.hash
        val previous = current
        when {
            previous == null -> enterFeed(strong, settled, weak, now, events)

            strong != null || previous.strong != null ->
                if (strong != null &&
                    strong != previous.strong
                ) {
                    show(strong, null, weak, isCounted(strong, null), now, events)
                }

            settled != null || visitUsesIndex -> followIndex(previous, settled, weak, now, events)

            // No fingerprint is defined for this app: every swipe is the next Short (ADR-059).
            detection.eachSwipeIsAShort ->
                if (swiped) followSwipe(now, events)

            else -> followWeak(previous, weak, now, events)
        }
    }

    private fun enterFeed(
        strong: Long?,
        settled: Int?,
        weak: Long?,
        now: Duration,
        events: MutableList<TrackerEvent>
    ) {
        if (settled != null) visitUsesIndex = true
        visitFeed.clear()
        visitFeed += weak
        feedPosition = 0
        show(strong, settled, weak, isCounted(strong, settled), now, events)
    }

    private fun followIndex(
        previous: Current,
        settled: Int?,
        weak: Long?,
        now: Duration,
        events: MutableList<TrackerEvent>
    ) {
        val isNew =
            when {
                settled == null -> false

                previous.index != null -> settled != previous.index

                // First settled index of a visit that started at the top of the feed: same Short.
                else -> visitUsesIndex || settled != 0
            }
        if (isNew && settled != null) inferStartIndex(previous, settled)
        if (settled != null) visitUsesIndex = true
        if (isNew) {
            show(null, settled, weak, isCounted(null, settled), now, events)
        } else {
            current = previous.copy(index = previous.index ?: settled, weak = previous.weak ?: weak)
        }
    }

    private fun followWeak(
        previous: Current,
        weak: Long?,
        now: Duration,
        events: MutableList<TrackerEvent>
    ) {
        // The time bar appears late (or never, on ad Shorts): an unreadable fingerprint is never a move.
        if (weak == null) return
        if (weak == previous.weak) {
            followSameAuthor(weak, now, events)
            return
        }
        sameAfterSwipeAt = null
        val swipe = lastSwipeAt
        if (swipe == null || now.minus(swipe) > swipeWindow) {
            // No swipe: a late or flickering time bar on the same Short. Adopt a first reading only.
            if (previous.weak == null) {
                current = previous.copy(weak = weak)
                visitFeed[feedPosition] = weak
            }
            return
        }
        lastSwipeAt = null
        lastMoveAt = now
        when {
            feedPosition > 0 && visitFeed[feedPosition - 1] == weak -> feedPosition--

            feedPosition + 1 < visitFeed.size && visitFeed[feedPosition + 1] == weak -> feedPosition++

            else -> {
                // A Short we haven't seen in this visit: anything beyond the current position is stale.
                while (visitFeed.size > feedPosition + 1) visitFeed.removeAt(visitFeed.lastIndex)
                countedPositions.removeAll { it > feedPosition }
                visitFeed += weak
                feedPosition++
            }
        }
        show(null, null, weak, feedPosition in countedPositions, now, events)
    }

    /**
     * A weak fingerprint isn't unique (the author on Facebook, the length on YouTube), so the next Reel
     * by the same author looks unchanged. A swipe whose fingerprint still hasn't changed once the swipe
     * window has passed was a move to such a Reel
     * (ADR-067); a fingerprint change within the window is the ordinary path above. A swipe that
     * snapped back counts too: an extra count only means blocking a little sooner.
     */
    private fun followSameAuthor(
        weak: Long,
        now: Duration,
        events: MutableList<TrackerEvent>
    ) {
        val swipe = lastSwipeAt
        if (swipe == now) {
            sameAfterSwipeAt = swipe
            return
        }
        val pending = sameAfterSwipeAt ?: return
        if (now.minus(pending) <= swipeWindow) return
        sameAfterSwipeAt = null
        lastSwipeAt = null
        lastMoveAt = now
        while (visitFeed.size > feedPosition + 1) visitFeed.removeAt(visitFeed.lastIndex)
        countedPositions.removeAll { it > feedPosition }
        visitFeed += weak
        feedPosition++
        show(null, null, weak, seen = false, now, events)
    }

    private fun followSwipe(
        now: Duration,
        events: MutableList<TrackerEvent>
    ) {
        lastSwipeAt = null
        lastMoveAt = now
        visitFeed += null
        feedPosition = visitFeed.lastIndex
        show(null, null, null, seen = false, now, events)
    }

    // One call site per identity path; the arguments are exactly what a Short on screen is made of.
    @Suppress("LongParameterList")
    private fun show(
        strong: Long?,
        index: Int?,
        weak: Long?,
        seen: Boolean,
        now: Duration,
        events: MutableList<TrackerEvent>
    ) {
        current = Current(strong, index, weak, shownAt = now, counted = seen)
        if (!seen) events += TrackerEvent.UnseenShortShown
    }

    /**
     * The first Short of a visit has no index until the user swipes. The paged feed moves one item
     * per swipe, so a counted first Short sat at `settled - 1`; remember that so swiping back to it
     * doesn't count it again.
     */
    private fun inferStartIndex(
        previous: Current,
        settled: Int
    ) {
        if (previous.index == null && previous.counted && settled > 0) visitCountedIndices += settled - 1
    }

    /** Time until the current Short qualifies as watched; null when nothing is pending. */
    fun nextCheckIn(
        now: Duration,
        minWatch: Duration
    ): Duration? {
        val short = current ?: return null
        if (short.counted) return null
        val due = short.shownAt.plus(minWatch).minus(now)
        return if (due.isNegative) Duration.ZERO else due
    }

    /** Leaves the current visit, flushing watch time. Keeps the session LRU. */
    fun leave(): List<TrackerEvent> = mutableListOf<TrackerEvent>().also { if (packageName != null) exitVisit(it) }

    /** Forgets everything, including the session LRU (service stopped or counting disabled). */
    fun reset() {
        clearVisit()
        countedStrong.clear()
        pendingWatch = Duration.ZERO
    }

    private fun isCounted(
        strong: Long?,
        index: Int?
    ): Boolean =
        when {
            strong != null -> strong in countedStrong
            index != null -> index in visitCountedIndices
            else -> false
        }

    private fun checkDwell(
        now: Duration,
        minWatch: Duration,
        events: MutableList<TrackerEvent>
    ) {
        val short = current ?: return
        if (short.counted || now.minus(short.shownAt) < minWatch) return
        current = short.copy(counted = true)
        when {
            short.strong != null -> rememberStrong(short.strong)
            short.index != null -> visitCountedIndices += short.index
            else -> countedPositions += feedPosition
        }
        events += TrackerEvent.ShortViewed
    }

    private fun rememberStrong(hash: Long) {
        countedStrong.remove(hash)
        countedStrong.add(hash)
        while (countedStrong.size > lruCapacity) countedStrong.remove(countedStrong.first())
    }

    private fun accumulateWatch(
        now: Duration,
        events: MutableList<TrackerEvent>
    ) {
        lastShortsAt?.let { last ->
            val delta = now.minus(last)
            if (!delta.isNegative) pendingWatch = pendingWatch.plus(if (delta > maxGap) maxGap else delta)
        }
        lastShortsAt = now
        if (pendingWatch >= flushEvery) flushWatch(events)
    }

    private fun flushWatch(events: MutableList<TrackerEvent>) {
        if (!pendingWatch.isZero) events += TrackerEvent.WatchTime(pendingWatch, visitPlatform)
        pendingWatch = Duration.ZERO
    }

    private fun exitVisit(events: MutableList<TrackerEvent>) {
        flushWatch(events)
        clearVisit()
    }

    private fun clearVisit() {
        packageName = null
        visitPlatform = null
        current = null
        visitUsesIndex = false
        visitCountedIndices.clear()
        visitFeed.clear()
        feedPosition = 0
        countedPositions.clear()
        lastSwipeAt = null
        lastMoveAt = null
        sameAfterSwipeAt = null
        lastShortsAt = null
        fingerprintWarned = false
    }

    companion object {
        const val DEFAULT_LRU_CAPACITY = 50
        val DEFAULT_MAX_GAP: Duration = Duration.ofSeconds(10)
        val DEFAULT_FLUSH: Duration = Duration.ofSeconds(5)

        /** A fingerprint change within this long after a swipe counts as moving one Short. */
        val DEFAULT_SWIPE_WINDOW: Duration = Duration.ofSeconds(2)

        /** Scroll events this soon after a move belong to the same swipe. */
        private val SWIPE_DEBOUNCE: Duration = Duration.ofMillis(700)
    }
}
