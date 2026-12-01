package com.nakibul.hassan.reelsblocker.blocker.engine.track

import com.nakibul.hassan.reelsblocker.blocker.engine.detect.Detection
import com.nakibul.hassan.reelsblocker.blocker.engine.rules.FingerprintStrength
import com.nakibul.hassan.reelsblocker.blocker.engine.screen.ScrollInfo
import java.time.Duration

sealed interface TrackerEvent {
    /** A Short not counted before in this session is now on screen. */
    data object UnseenShortShown : TrackerEvent

    /** The current Short met the "counts as watched" rule (brief §5.5.4). */
    data object ShortViewed : TrackerEvent

    /** Time spent on Shorts since the last flush (allowance mode). */
    data class WatchTime(val duration: Duration) : TrackerEvent

    /** The rules define a fingerprint but it couldn't be read: layout probably changed (§5.5.7). */
    data object FingerprintUnavailable : TrackerEvent
}

/**
 * Infers "a new Short is on screen" and "a Short was watched" from successive detections
 * (brief §5.5, ADR-027). Pure, single-threaded, memory-only.
 *
 * Identity, strongest first:
 * 1. STRONG fingerprint (browser `/shorts/<id>` hash): de-duplicated across the whole session via an
 *    LRU of [lruCapacity] salted hashes.
 * 2. Settled feed index (`fromIndex == toIndex`): de-duplicated within one visit to the Shorts feed.
 *    Once a visit has index information, weak fingerprints are ignored.
 * 3. WEAK fingerprint (e.g. the Short's duration): change detection only, never de-duplication,
 *    because different Shorts can share it.
 */
class ShortsSessionTracker(
    private val lruCapacity: Int = DEFAULT_LRU_CAPACITY,
    private val maxGap: Duration = DEFAULT_MAX_GAP,
    private val flushEvery: Duration = DEFAULT_FLUSH
) {
    private data class Current(
        val strong: Long?,
        val index: Int?,
        val weak: Long?,
        val shownAt: Duration,
        val counted: Boolean
    )

    private var packageName: String? = null
    private var current: Current? = null
    private var visitUsesIndex = false
    private val visitCountedIndices = HashSet<Int>()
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
            exitVisit(events)
        }
        if (!detection.isShort) return events
        this.packageName = packageName

        accumulateWatch(now, events)
        if (detection.fingerprintExpected && detection.fingerprint == null && !fingerprintWarned) {
            fingerprintWarned = true
            events += TrackerEvent.FingerprintUnavailable
        }
        updateCurrent(detection, scroll?.takeIf { it.isSettled }?.fromIndex, now, events)
        checkDwell(now, minWatch, events)
        return events
    }

    private fun updateCurrent(
        detection: Detection,
        settled: Int?,
        now: Duration,
        events: MutableList<TrackerEvent>
    ) {
        val strong = detection.fingerprint?.takeIf { it.strength == FingerprintStrength.STRONG }?.hash
        val weak = detection.fingerprint?.takeIf { it.strength == FingerprintStrength.WEAK }?.hash
        val previous = current
        val isNew = previous == null || isNewShort(previous, strong, settled, weak)
        if (isNew && previous != null && settled != null) inferStartIndex(previous, settled)
        if (settled != null) visitUsesIndex = true
        if (isNew) {
            val seen = isCounted(strong, settled)
            current = Current(strong, settled, weak, shownAt = now, counted = seen)
            if (!seen) events += TrackerEvent.UnseenShortShown
        } else {
            current = previous?.copy(index = previous.index ?: settled, weak = previous.weak ?: weak)
        }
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
        packageName = null
        current = null
        visitUsesIndex = false
        visitCountedIndices.clear()
        countedStrong.clear()
        lastShortsAt = null
        pendingWatch = Duration.ZERO
        fingerprintWarned = false
    }

    private fun isNewShort(
        previous: Current,
        strong: Long?,
        settled: Int?,
        weak: Long?
    ): Boolean =
        when {
            strong != null || previous.strong != null -> strong != null && strong != previous.strong

            settled != null && previous.index != null -> settled != previous.index

            // First settled index of a visit that started at the top of the feed: same Short.
            settled != null -> visitUsesIndex || settled != 0

            visitUsesIndex -> false

            weak != null && previous.weak != null -> weak != previous.weak

            else -> false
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
        short.strong?.let(::rememberStrong)
        short.index?.let(visitCountedIndices::add)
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
        if (!pendingWatch.isZero) events += TrackerEvent.WatchTime(pendingWatch)
        pendingWatch = Duration.ZERO
    }

    private fun exitVisit(events: MutableList<TrackerEvent>) {
        flushWatch(events)
        packageName = null
        current = null
        visitUsesIndex = false
        visitCountedIndices.clear()
        lastShortsAt = null
        fingerprintWarned = false
    }

    companion object {
        const val DEFAULT_LRU_CAPACITY = 50
        val DEFAULT_MAX_GAP: Duration = Duration.ofSeconds(10)
        val DEFAULT_FLUSH: Duration = Duration.ofSeconds(5)
    }
}
