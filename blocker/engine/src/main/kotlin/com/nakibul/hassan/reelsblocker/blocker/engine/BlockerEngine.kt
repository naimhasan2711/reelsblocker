package com.nakibul.hassan.reelsblocker.blocker.engine

import com.nakibul.hassan.reelsblocker.blocker.engine.action.ActionDecider
import com.nakibul.hassan.reelsblocker.blocker.engine.action.BlockDecision
import com.nakibul.hassan.reelsblocker.blocker.engine.action.EscalationConfig
import com.nakibul.hassan.reelsblocker.blocker.engine.action.EventThrottle
import com.nakibul.hassan.reelsblocker.blocker.engine.action.HealthEvent
import com.nakibul.hassan.reelsblocker.blocker.engine.detect.ChannelMatcher
import com.nakibul.hassan.reelsblocker.blocker.engine.detect.Detection
import com.nakibul.hassan.reelsblocker.blocker.engine.detect.DetectionEngine
import com.nakibul.hassan.reelsblocker.blocker.engine.detect.ShortFingerprinter
import com.nakibul.hassan.reelsblocker.blocker.engine.rules.AppTarget
import com.nakibul.hassan.reelsblocker.blocker.engine.rules.DetectionRuleSet
import com.nakibul.hassan.reelsblocker.blocker.engine.rules.appPlatform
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
    /**
     * The app each of [usageEvents] belongs to, by index. Watch time flushed when leaving one app
     * for another belongs to the app that was left, not to [detection]'s.
     */
    val usagePlatforms: List<ShortsPlatform?> = emptyList(),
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
    private val channelMatcher = ChannelMatcher()

    /** YouTube channels blocked by name (ADR-073), set by the service from the policy. */
    var blockedChannels: List<String> = emptyList()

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
        val channelBlocked = isBlockedChannel(event.packageName, query, states.youtube)
        val result =
            detection.evaluate(event.packageName, query)?.onlyFor(platforms)
                ?: CHANNEL_SCREEN.takeIf { channelBlocked }
                ?: return EngineOutput.NONE
        // A browser page that is neither site has no platform; YouTube's state then only ends episodes.
        val state = states.of(result.platform ?: ShortsPlatform.YouTube)

        val usage = translate(track(event, result, state), states, result.platform, event.packageName)
        val decided =
            decider.decide(state, event.packageName, result, usage.limitTriggered, event.at, event.lag, channelBlocked)
        val dwell = minWatch(state)?.let { tracker.nextCheckIn(event.at, it) }
        // A Short that plays without touching the screen sends no events; re-check while on Shorts
        // in allowance mode so all of its time counts, not only the moments the screen changed.
        val watchTick = WATCH_TICK.takeIf { state is BlockingState.Active.Allowance && result.isShort }
        return EngineOutput(
            decision = decided.decision,
            usageEvents = usage.events,
            usagePlatforms = usage.platforms,
            health = usage.health + listOfNotNull(decided.health),
            recheckIn = listOfNotNull(decided.recheckIn, dwell, watchTick).minOrNull(),
            detection = result
        )
    }

    private class Translation(
        val events: List<UsageEvent>,
        val platforms: List<ShortsPlatform?>,
        val health: List<HealthEvent>,
        val limitTriggered: Boolean
    )

    /** Maps tracker facts to domain usage events for the current mode. */
    private fun translate(
        trackerEvents: List<TrackerEvent>,
        states: BlockingStates,
        platform: ShortsPlatform?,
        packageName: String
    ): Translation {
        val state = states.of(platform ?: ShortsPlatform.YouTube)
        val counting = state as? BlockingState.Active.Counting
        val usage = mutableListOf<UsageEvent>()
        val platforms = mutableListOf<ShortsPlatform?>()
        val health = mutableListOf<HealthEvent>()
        var limitTriggered = false
        for (trackerEvent in trackerEvents) {
            when (trackerEvent) {
                // A Short that just triggered the lock is blocked, so it isn't a watched Short.
                TrackerEvent.ShortViewed ->
                    if (!limitTriggered) {
                        usage += UsageEvent.ShortViewed
                        platforms += platform
                        limitTriggered = counting?.lockOnNextCount == true
                    }

                TrackerEvent.UnseenShortShown ->
                    if (counting?.lockOnNextShort == true) {
                        usage += UsageEvent.UnseenShortAtLimit
                        platforms += platform
                        limitTriggered = true
                    }

                // Charged to the app it was spent in, under that app's own allowance (ADR-053).
                is TrackerEvent.WatchTime -> {
                    val spentOn = trackerEvent.platform ?: platform
                    if (states.of(spentOn ?: ShortsPlatform.YouTube) is BlockingState.Active.Allowance) {
                        usage += UsageEvent.WatchTime(trackerEvent.duration)
                        platforms += spentOn
                    }
                }

                TrackerEvent.FingerprintUnavailable -> health += HealthEvent.FingerprintUnavailable(packageName)
            }
        }
        return Translation(usage, platforms, health, limitTriggered)
    }

    /**
     * A blocked channel's video or page in the YouTube app (browsers aren't covered yet). Follows the
     * master switch and schedules like everything else: not while YouTube's state is idle.
     */
    private fun isBlockedChannel(
        packageName: String,
        query: ScreenQuery,
        youtube: BlockingState
    ): Boolean =
        blockedChannels.isNotEmpty() &&
            youtube !is BlockingState.Off &&
            youtube !is BlockingState.Pending &&
            youtube != BlockingState.OutsideSchedule &&
            ruleSet.targetFor(packageName) is AppTarget &&
            appPlatform(packageName) == ShortsPlatform.YouTube &&
            channelMatcher.matches(packageName, query, blockedChannels)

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

    private companion object {
        /** How often watch time is sampled while a Short plays untouched (allowance mode). */
        val WATCH_TICK: Duration = Duration.ofSeconds(5)

        /** Stands in when the detector had nothing to say about a blocked channel's screen. */
        val CHANNEL_SCREEN =
            Detection(isShort = false, isYouTubeSurface = true, score = 0.0, platform = ShortsPlatform.YouTube)
    }
}
