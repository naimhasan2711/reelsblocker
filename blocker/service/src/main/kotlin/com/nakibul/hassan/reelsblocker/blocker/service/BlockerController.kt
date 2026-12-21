package com.nakibul.hassan.reelsblocker.blocker.service

import com.nakibul.hassan.reelsblocker.blocker.engine.BlockerEngine
import com.nakibul.hassan.reelsblocker.blocker.engine.EngineOutput
import com.nakibul.hassan.reelsblocker.blocker.engine.action.BlockAction
import com.nakibul.hassan.reelsblocker.blocker.engine.action.BlockDecision
import com.nakibul.hassan.reelsblocker.blocker.engine.action.BlockReason
import com.nakibul.hassan.reelsblocker.blocker.engine.action.EventThrottle
import com.nakibul.hassan.reelsblocker.blocker.engine.action.HealthEvent
import com.nakibul.hassan.reelsblocker.blocker.engine.rules.AppTarget
import com.nakibul.hassan.reelsblocker.blocker.engine.rules.DetectionRuleSet
import com.nakibul.hassan.reelsblocker.blocker.engine.rules.RuleSetSource
import com.nakibul.hassan.reelsblocker.blocker.engine.rules.appPlatform
import com.nakibul.hassan.reelsblocker.blocker.engine.screen.EventKind
import com.nakibul.hassan.reelsblocker.blocker.engine.screen.ScreenEvent
import com.nakibul.hassan.reelsblocker.blocker.engine.screen.ScrollInfo
import com.nakibul.hassan.reelsblocker.blocker.service.health.ServiceHealthTracker
import com.nakibul.hassan.reelsblocker.blocker.service.screen.ClosableScreenQuery
import com.nakibul.hassan.reelsblocker.core.common.dispatchers.Dispatcher
import com.nakibul.hassan.reelsblocker.core.common.dispatchers.ReelsDispatcher
import com.nakibul.hassan.reelsblocker.core.common.logging.AppLogger
import com.nakibul.hassan.reelsblocker.core.common.telemetry.HealthSignals
import com.nakibul.hassan.reelsblocker.core.common.time.TimeSource
import com.nakibul.hassan.reelsblocker.core.domain.repository.TimeChangeSignal
import com.nakibul.hassan.reelsblocker.core.domain.usecase.CheckpointDeadlinesUseCase
import com.nakibul.hassan.reelsblocker.core.domain.usecase.ObserveBlockingStateUseCase
import com.nakibul.hassan.reelsblocker.core.domain.usecase.ObservePolicyUseCase
import com.nakibul.hassan.reelsblocker.core.domain.usecase.RecordStatsUseCase
import com.nakibul.hassan.reelsblocker.core.domain.usecase.RecordUsageEventUseCase
import com.nakibul.hassan.reelsblocker.core.model.Audience
import com.nakibul.hassan.reelsblocker.core.model.BlockingState
import com.nakibul.hassan.reelsblocker.core.model.BlockingStates
import com.nakibul.hassan.reelsblocker.core.model.LimitAction
import com.nakibul.hassan.reelsblocker.core.model.PlatformShare
import com.nakibul.hassan.reelsblocker.core.model.ShortsPlatform
import com.nakibul.hassan.reelsblocker.core.model.StatsDelta
import com.nakibul.hassan.reelsblocker.core.model.UsageEffect
import com.nakibul.hassan.reelsblocker.core.model.UsageEvent
import java.time.Duration
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/** What the controller needs from the Android service. Implemented by [BlockerAccessibilityService]. */
interface BlockerHost {
    /** Restricts the service to these packages (brief §3.3: dynamic `serviceInfo.packageNames`). */
    fun setTargetPackages(packages: Set<String>)

    /** The window of [packageName], or null if it isn't on screen. Caller closes it. */
    fun openScreen(packageName: String): ClosableScreenQuery?

    /** [platform] is the app whose screen was detected (null: a browser page of neither site). */
    fun perform(
        decision: BlockDecision,
        packageName: String,
        platform: ShortsPlatform?
    )

    /**
     * Whether [packageName] has the focused window. In split screen or picture-in-picture the
     * service covers the app instead of pressing BACK, so its Short stays on screen by design.
     */
    fun isFocused(packageName: String): Boolean = true
}

/** Accessibility event metadata extracted on the main thread. [sourceViewId] is read lazily. */
class RawEvent(
    val packageName: String,
    val kind: EventKind,
    val scroll: ScrollInfo? = null,
    /** Time between the system creating the event and our service receiving it. */
    val deliveryDelayMillis: Long = 0,
    val sourceViewId: () -> String? = { null },
    /** Class of the view that scrolled, for apps without view ids (ADR-058). */
    val className: String? = null
)

/**
 * Glue between the accessibility service and the pure engine (brief §3.3, ARCHITECTURE §3).
 *
 * - The main thread does only cached-state and package checks plus throttling; everything else
 *   runs on the single-threaded evaluator dispatcher, which also confines the engine.
 * - The blocking state and rules are cached in memory from flows, so the hot path never reads disk.
 * - Usage events are persisted in order through one channel consumer; stats (numbers only) follow
 *   the same path, and each blocking episode counts as one blocked Short.
 */
// Every parameter is a separate Hilt-injected collaborator; bundling them would only hide dependencies.
@Suppress("LongParameterList")
class BlockerController
@Inject
constructor(
    private val observeState: ObserveBlockingStateUseCase,
    private val observePolicy: ObservePolicyUseCase,
    private val rules: RuleSetSource,
    private val recordUsage: RecordUsageEventUseCase,
    private val recordStats: RecordStatsUseCase,
    private val checkpoint: CheckpointDeadlinesUseCase,
    private val timeChanges: TimeChangeSignal,
    private val health: ServiceHealthTracker,
    private val healthSignals: HealthSignals,
    private val time: TimeSource,
    private val logger: AppLogger,
    @Dispatcher(ReelsDispatcher.Evaluator) private val evaluator: CoroutineDispatcher
) {
    /** Each app's state (ADR-053), cached from the domain. */
    @Volatile
    var states: BlockingStates = BlockingStates()
        private set

    /** YouTube's state: the only one that can lock a whole app (the Blocked screen). */
    val state: BlockingState get() = states.youtube

    @Volatile
    private var ruleSet: DetectionRuleSet = rules.rules.value

    /** A child's phone (ADR-055), cached from the policy for the blocked screen's wording. */
    @Volatile
    var forChild: Boolean = false
        private set

    /** Apps the user blocks (ADR-052), cached from the policy. */
    @Volatile
    private var platforms: Set<ShortsPlatform> = ShortsPlatform.entries.toSet()

    /** Packages the service listens to: rule targets minus switched-off apps. */
    @Volatile
    private var watched: Set<String> = ruleSet.packages

    private var scope: CoroutineScope? = null
    private var host: BlockerHost? = null
    private var engine: BlockerEngine? = null
    private val mainThrottle = EventThrottle()
    private val rechecks = HashMap<String, Job>()

    /**
     * The newest event per package still waiting for the evaluator. A swipe sends a burst of events;
     * they collapse into one evaluation of the latest screen instead of queueing up (ADR-064).
     */
    private val pending = ConcurrentHashMap<String, PendingEvent>()

    private class PendingEvent(val event: ScreenEvent, val deliveryDelayMillis: Long)

    /** Usage events with the platform they happened on (stats split, ADR-051). */
    private val usage = Channel<Pair<UsageEvent, ShortsPlatform?>>(Channel.UNLIMITED)
    private val blockedStats = Channel<StatsDelta>(Channel.UNLIMITED)
    private val lastBlockAt = HashMap<String, Duration>()

    fun start(host: BlockerHost) {
        stop()
        this.host = host
        // An unexpected error in one evaluation must not crash the service: on some phones (vivo)
        // a crashed accessibility service stays switched off. Log it and carry on with the next event.
        val crashGuard =
            CoroutineExceptionHandler { _, e -> logger.warn(TAG, e) { "blocker job failed" } }
        val newScope = CoroutineScope(SupervisorJob() + evaluator + crashGuard)
        scope = newScope
        engine = BlockerEngine(rules.rules.value)
        newScope.launch { observeState.all().collect { states = it } }
        newScope.launch {
            observePolicy().map { it.lock.audience == Audience.Child }.distinctUntilChanged().collect { forChild = it }
        }
        newScope.launch {
            var applied: DetectionRuleSet? = null
            val choices = observePolicy().map { it.platforms to it.blockedChannels }.distinctUntilChanged()
            combine(rules.rules, choices, ::Pair)
                .collect { (latest, choice) ->
                    val (chosen, channels) = choice
                    if (latest !== applied) {
                        applied = latest
                        ruleSet = latest
                        engine?.updateRules(latest)
                        health.onRulesChanged()
                    }
                    platforms = chosen
                    engine?.blockedChannels = channels
                    watched = watchedPackages(latest, chosen, channels.isNotEmpty())
                    host.setTargetPackages(watched)
                }
        }
        newScope.launch {
            for ((event, platform) in usage) {
                safely("record usage") {
                    val effects = recordUsage(event, platform ?: ShortsPlatform.YouTube)
                    recordStats(statsFor(event, effects, platform))
                }
            }
        }
        newScope.launch { for (delta in blockedStats) safely("record stats") { recordStats(delta) } }
        newScope.launch {
            while (true) {
                safely("checkpoint") { checkpoint() }
                delay(CHECKPOINT_INTERVAL.toMillis())
            }
        }
        newScope.launch { timeChanges.changes.collect { safely("checkpoint") { checkpoint() } } }
        health.onConnected()
    }

    /** Called on the main thread for every accessibility event. Must stay cheap. */
    fun onEvent(event: RawEvent) {
        if (states.isIdle || event.packageName !in watched) return
        // YouTube 21.47 reports no indices (-1): every feed scroll is still a swipe signal.
        val scroll = if (event.kind == EventKind.VIEW_SCROLLED) feedScroll(event) ?: return else null
        val screenEvent = ScreenEvent(event.packageName, event.kind, time.elapsedRealtime(), scroll)
        if (!mainThrottle.allow(screenEvent)) return
        val scope = scope ?: return
        val queued = PendingEvent(screenEvent, event.deliveryDelayMillis)
        var isNew = false
        pending.compute(event.packageName) { _, older ->
            isNew = older == null
            // Keep the burst's swipe: a later content change mustn't erase the scroll signal.
            if (older == null || screenEvent.scroll != null || older.event.scroll == null) {
                queued
            } else {
                PendingEvent(screenEvent.copy(scroll = older.event.scroll), older.deliveryDelayMillis)
            }
        }
        if (isNew) {
            scope.launch {
                pending.remove(event.packageName)?.let { evaluate(it.event, it.deliveryDelayMillis) }
            }
        }
    }

    /**
     * A switched-off app's own package isn't watched at all; browsers stay (they serve every site).
     * YouTube stays watched while channels are blocked, even with its Shorts allowed (ADR-073).
     */
    private fun watchedPackages(
        rules: DetectionRuleSet,
        chosen: Set<ShortsPlatform>,
        channelsBlocked: Boolean
    ): Set<String> =
        rules.packages.filterTo(linkedSetOf()) { pkg ->
            val platform = appPlatform(pkg)
            rules.targetFor(pkg) !is AppTarget ||
                platform in chosen ||
                (channelsBlocked && platform == ShortsPlatform.YouTube)
        }

    /** The scroll info, only when the scroll came from a Shorts feed container; reads the source id lazily. */
    private fun feedScroll(event: RawEvent): ScrollInfo? {
        val scroll = event.scroll ?: return null
        return when {
            ruleSet.isSwipeClass(event.packageName, event.className) -> SWIPE_ONLY
            ruleSet.isFeedContainer(event.packageName, event.sourceViewId()) -> scroll
            else -> null
        }
    }

    /** True when [packageName] is a YouTube app and YouTube is locked with "pause all of YouTube". */
    fun locksAllOf(packageName: String): Boolean {
        if (!isYouTubeApp(packageName)) return false
        val youtube = states.youtube
        return youtube is BlockingState.LockedOut && youtube.action == LimitAction.LockAllYouTube
    }

    /** A YouTube app (not a browser, which serves other sites too). */
    fun isYouTubeApp(packageName: String): Boolean =
        ruleSet.targetFor(packageName) is AppTarget && appPlatform(packageName) == ShortsPlatform.YouTube

    /** Debug builds only: what happened to a floating YouTube player (ADR-071). */
    fun logPictureInPicture(
        packageName: String,
        closed: Boolean
    ) = logger.debug(TAG) { "pip pkg=$packageName closed=$closed" }

    fun stop() {
        scope?.cancel()
        scope = null
        rechecks.clear()
        pending.clear()
        lastBlockAt.clear()
        engine?.reset()
        engine = null
        host = null
        mainThrottle.reset()
        health.onDisconnected()
    }

    private fun evaluate(
        event: ScreenEvent,
        deliveryDelayMillis: Long = 0
    ) {
        val engine = engine ?: return
        val host = host ?: return
        val query = host.openScreen(event.packageName) ?: return
        val started = System.nanoTime()
        val lag = Duration.ofMillis(
            deliveryDelayMillis + time.elapsedRealtime().minus(event.at).toMillis().coerceAtLeast(0)
        )
        val output =
            try {
                query.use { engine.onEvent(event.copy(lag = lag), it, states, platforms) }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (
                @Suppress("TooGenericExceptionCaught") e: RuntimeException
            ) {
                // A window that changed under us, or a rule the engine can't handle: skip this event.
                logger.warn(TAG, e) { "evaluation failed pkg=${event.packageName}" }
                return
            }
        health.recordEvaluation(System.nanoTime() - started)
        output.decision?.let { decision ->
            // Debug builds only (release logger is a no-op): action, package and timing, no content.
            logger.debug(TAG) {
                val queued = time.elapsedRealtime().minus(event.at).toMillis()
                "action=${decision.action} reason=${decision.reason} pkg=${event.packageName} " +
                    "kind=${event.kind} latencyMs=${deliveryDelayMillis + queued}"
            }
        }
        handle(event.packageName, output, host)
    }

    private fun handle(
        packageName: String,
        output: EngineOutput,
        host: BlockerHost
    ) {
        val platform = output.detection?.platform
        output.decision?.let {
            host.perform(it, packageName, platform)
            countBlocked(packageName, it, platform)
        }
        output.usageEvents.forEachIndexed { index, event ->
            val spentOn = output.usagePlatforms.getOrNull(index) ?: platform
            logger.debug(TAG) {
                "usage=${event::class.simpleName} pkg=$packageName state=${state::class.simpleName}"
            }
            usage.trySend(event to spentOn)
        }
        output.health.forEach { event ->
            // Split screen / PiP: the app is covered rather than navigated away, so its Short staying
            // on screen is expected, not a sign that detection needs an update.
            if (event is HealthEvent.EscalationExhausted && host.isFocused(packageName)) {
                health.onEscalationExhausted()
                healthSignals.detectionEscalated(ruleSet.version, packageName)
            }
        }
        output.recheckIn?.let { scheduleRecheck(packageName, it) }
    }

    /**
     * One blocked Short per blocking episode: the BACK, BACK, HOME escalation of a single Short
     * arrives within [EPISODE_WINDOW] and is counted once.
     */
    private fun countBlocked(
        packageName: String,
        decision: BlockDecision,
        platform: ShortsPlatform?
    ) {
        // Limits and blocked channels (ADR-073) aren't blocked Shorts.
        if (decision.action != BlockAction.Back || decision.reason in NOT_A_BLOCKED_SHORT) return
        val now = time.elapsedRealtime()
        val last = lastBlockAt[packageName]
        lastBlockAt[packageName] = now
        if (last == null || now.minus(last) > EPISODE_WINDOW) {
            blockedStats.trySend(withShare(StatsDelta(shortsBlocked = 1), platform))
        }
    }

    private fun statsFor(
        event: UsageEvent,
        effects: List<UsageEffect>,
        platform: ShortsPlatform?
    ): StatsDelta {
        val locks = effects.count { it is UsageEffect.LimitReached }
        val delta =
            when (event) {
                UsageEvent.ShortViewed -> StatsDelta(shortsWatched = 1, locks = locks)
                is UsageEvent.WatchTime -> StatsDelta(watchTime = event.duration, locks = locks)
                UsageEvent.UnseenShortAtLimit -> StatsDelta(locks = locks)
            }
        return withShare(delta, platform)
    }

    /** Records the Instagram or Facebook part of [delta]; YouTube is the rest of the totals. */
    private fun withShare(
        delta: StatsDelta,
        platform: ShortsPlatform?
    ): StatsDelta {
        val share = PlatformShare(delta.shortsWatched, delta.watchTime, delta.shortsBlocked)
        return when (platform) {
            ShortsPlatform.Instagram -> delta.copy(instagram = share)
            ShortsPlatform.Facebook -> delta.copy(facebook = share)
            ShortsPlatform.TikTok -> delta.copy(tiktok = share)
            ShortsPlatform.YouTube, null -> delta
        }
    }

    private fun scheduleRecheck(
        packageName: String,
        after: Duration
    ) {
        rechecks.remove(packageName)?.cancel()
        val job =
            scope?.launch {
                delay(after.toMillis())
                rechecks.remove(packageName)
                evaluate(ScreenEvent(packageName, EventKind.RECHECK, time.elapsedRealtime()))
            } ?: return
        rechecks[packageName] = job
    }

    @Suppress("TooGenericExceptionCaught")
    private suspend fun safely(
        what: String,
        block: suspend () -> Unit
    ) {
        try {
            block()
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            // Storage failures must never stop blocking; the next event or checkpoint retries.
            logger.warn(TAG, e) { "$what failed" }
        }
    }

    private companion object {
        const val TAG = "BlockerController"
        val EPISODE_WINDOW: Duration = Duration.ofSeconds(2)
        val CHECKPOINT_INTERVAL: Duration = Duration.ofMinutes(15)
        val NOT_A_BLOCKED_SHORT = setOf(BlockReason.LimitReached, BlockReason.ChannelBlocked)
    }
}

/** A swipe whose indices aren't positions (Facebook, ADR-058): never "settled", so only the swipe counts. */
private val SWIPE_ONLY = ScrollInfo(fromIndex = -1, toIndex = -1, itemCount = -1)
