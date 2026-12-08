package com.nakibul.hassan.reelsblocker.blocker.engine

import com.nakibul.hassan.reelsblocker.blocker.engine.action.ActionDecider
import com.nakibul.hassan.reelsblocker.blocker.engine.action.BlockDecision
import com.nakibul.hassan.reelsblocker.blocker.engine.action.EscalationConfig
import com.nakibul.hassan.reelsblocker.blocker.engine.action.EventThrottle
import com.nakibul.hassan.reelsblocker.blocker.engine.action.HealthEvent
import com.nakibul.hassan.reelsblocker.blocker.engine.detect.Detection
import com.nakibul.hassan.reelsblocker.blocker.engine.detect.DetectionEngine
import com.nakibul.hassan.reelsblocker.blocker.engine.detect.ShortFingerprinter
import com.nakibul.hassan.reelsblocker.blocker.engine.rules.DetectionRuleSet
import com.nakibul.hassan.reelsblocker.blocker.engine.screen.ScreenEvent
import com.nakibul.hassan.reelsblocker.blocker.engine.screen.ScreenQuery
import com.nakibul.hassan.reelsblocker.blocker.engine.track.ShortsSessionTracker
import com.nakibul.hassan.reelsblocker.blocker.engine.track.TrackerEvent
import com.nakibul.hassan.reelsblocker.core.model.BlockingState
import com.nakibul.hassan.reelsblocker.core.model.BlockingStates
import com.nakibul.hassan.reelsblocker.core.model.ShortsPlatform
import com.nakibul.hassan.reelsblocker.core.model.UsageEvent
import java.time.Duration

/** Everything the service must do after one event. */
data class EngineOutput(
    val decision: BlockDecision? = null,
    /** Persist these through `RecordUsageEventUseCase`, in order. */
    val usageEvents: List<UsageEvent> = emptyList(),
    val health: List<HealthEvent> = emptyList(),
    /** Ask again (with [com.nakibul.hassan.reelsblocker.blocker.engine.screen.EventKind.RECHECK]) after this long. */
    val recheckIn: Duration? = null,
    /** Debug Inspector only; never logged in release. */
    val detection: Detection? = null
) {
    companion object {
        val NONE = EngineOutput()
    }
}

private val ALL_PLATFORMS: Set<ShortsPlatform> = ShortsPlatform.entries.toSet()

/**
 * Facade over detection, Shorts counting and action decisions (brief §3.2). The service calls
 * [onEvent] on its single evaluator thread with the cached [BlockingState]; the engine never touches
 * disk or the network. Not thread-safe by design: confine it to one thread.
 */
class BlockerEngine(
    ruleSet: DetectionRuleSet,
    private val fingerprinter: ShortFingerprinter = ShortFingerprinter(),
    escalation: EscalationConfig = EscalationConfig()
) {
    private var detection = DetectionEngine(ruleSet, fingerprinter)
    private val tracker = ShortsSessionTracker()
    private val decider = ActionDecider(escalation)
    private val throttle = EventThrottle()

    val ruleSet: DetectionRuleSet get() = detection.ruleSet

    /** Same state for every app (tests and single-app callers). */
    fun onEvent(
        event: ScreenEvent,
        query: ScreenQuery,
        state: BlockingState,
        platforms: Set<ShortsPlatform> = ALL_PLATFORMS
    ): EngineOutput = onEvent(event, query, BlockingStates(state, state, state, state), platforms)

    /**
     * @param states each app's state (ADR-053); the detected screen's platform picks which one applies.
     * @param platforms apps the user blocks (ADR-052); the others' Shorts/Reels are ordinary screens.
     */
    fun onEvent(
        event: ScreenEvent,
        query: ScreenQuery,
        states: BlockingStates,
        platforms: Set<ShortsPlatform> = ALL_PLATFORMS
    ): EngineOutput {
        // Cheap path (acceptance criterion 4): no screen queries unless blocking can happen.
        if (states.isIdle) {
            tracker.reset()
            return EngineOutput.NONE
        }
        if (!throttle.allow(event)) return EngineOutput.NONE
        val result = detection.evaluate(event.packageName, query)?.onlyFor(platforms) ?: return EngineOutput.NONE
        // A browser page that is neither site has no platform; YouTube's state then only ends episodes.
        val state = states.of(result.platform ?: ShortsPlatform.YouTube)

        val usage = translate(track(event, result, state), state, event.packageName)
        val decided = decider.decide(state, event.packageName, result, usage.limitTriggered, event.at)
        val dwell = minWatch(state)?.let { tracker.nextCheckIn(event.at, it) }
        return EngineOutput(
            decision = decided.decision,
            usageEvents = usage.events,
            health = usage.health + listOfNotNull(decided.health),
            recheckIn = listOfNotNull(decided.recheckIn, dwell).minOrNull(),
            detection = result
        )
    }

    private class Translation(val events: List<UsageEvent>, val health: List<HealthEvent>, val limitTriggered: Boolean)

    /** Maps tracker facts to domain usage events for the current mode. */
    private fun translate(
        trackerEvents: List<TrackerEvent>,
        state: BlockingState,
        packageName: String
    ): Translation {
        val counting = state as? BlockingState.Active.Counting
        val usage = mutableListOf<UsageEvent>()
        val health = mutableListOf<HealthEvent>()
        var limitTriggered = false
        for (trackerEvent in trackerEvents) {
            when (trackerEvent) {
                // A Short that just triggered the lock is blocked, so it isn't a watched Short.
                TrackerEvent.ShortViewed ->
                    if (!limitTriggered) {
                        usage += UsageEvent.ShortViewed
                        limitTriggered = counting?.lockOnNextCount == true
                    }

                TrackerEvent.UnseenShortShown ->
                    if (counting?.lockOnNextShort == true) {
                        usage += UsageEvent.UnseenShortAtLimit
                        limitTriggered = true
                    }

                is TrackerEvent.WatchTime ->
                    if (state is BlockingState.Active.Allowance) usage += UsageEvent.WatchTime(trackerEvent.duration)

                TrackerEvent.FingerprintUnavailable -> health += HealthEvent.FingerprintUnavailable(packageName)
            }
        }
        return Translation(usage, health, limitTriggered)
    }

    /** A switched-off app's Short is just a screen: not counted, not blocked, never locked. */
    private fun Detection.onlyFor(platforms: Set<ShortsPlatform>): Detection =
        if (platform == null || platform in platforms) {
            this
        } else {
            copy(isShort = false, isYouTubeSurface = false, fingerprint = null, fingerprintExpected = false)
        }

    /** Installs newer rules without losing session state. */
    fun updateRules(ruleSet: DetectionRuleSet) {
        detection = DetectionEngine(ruleSet, fingerprinter)
    }

    /** Service stopped: forget all in-memory identities and rotate the salt (brief §4.3). */
    fun reset() {
        tracker.reset()
        decider.reset()
        throttle.reset()
        fingerprinter.rotate()
    }

    private fun track(
        event: ScreenEvent,
        result: Detection,
        state: BlockingState
    ): List<TrackerEvent> {
        val minWatch = minWatch(state)
        if (minWatch == null) {
            tracker.reset()
            return emptyList()
        }
        return tracker.onDetection(event.packageName, result, event.scroll, event.at, minWatch)
    }

    private fun minWatch(state: BlockingState): Duration? =
        when (state) {
            is BlockingState.Active.Counting -> state.minWatch
            is BlockingState.Active.Allowance -> Duration.ZERO
            else -> null
        }
}
