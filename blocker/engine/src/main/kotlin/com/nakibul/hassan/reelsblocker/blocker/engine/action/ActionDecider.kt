package com.nakibul.hassan.reelsblocker.blocker.engine.action

import com.nakibul.hassan.reelsblocker.blocker.engine.detect.Detection
import com.nakibul.hassan.reelsblocker.core.model.BlockingState
import com.nakibul.hassan.reelsblocker.core.model.LimitAction
import java.time.Duration

/** Global actions the service can perform (brief §5A). */
enum class BlockAction {
    /** `GLOBAL_ACTION_BACK`. */
    Back,

    /** `GLOBAL_ACTION_HOME` (escalation). */
    Home,

    /** Pause media, `GLOBAL_ACTION_HOME`, then show the Blocked screen (brief §5A.3). */
    LockApp
}

enum class BlockReason {
    /** Mode A: a Short was blocked. */
    ShortBlocked,

    /** The limit was just reached by this Short. */
    LimitReached,

    /** A lock is active. */
    LockedOut,

    /** A video or page of a channel the user blocked (ADR-073). */
    ChannelBlocked
}

data class BlockDecision(val action: BlockAction, val reason: BlockReason)

/** Timing rules (brief §3.3, ADR-028). */
data class EscalationConfig(
    /** Minimum gap between the end of one blocking episode and the start of the next. */
    val debounce: Duration = DEFAULT_DEBOUNCE,
    /** Re-check delay within an episode before escalating. */
    val recheck: Duration = DEFAULT_RECHECK,
    /**
     * Longest re-check delay when events arrive late. A slow phone delivers events that predate our
     * BACK; judging BACK by them escalated to HOME although BACK was working (ADR-071).
     */
    val maxRecheck: Duration = DEFAULT_MAX_RECHECK,
    /** BACK attempts before one HOME. */
    val maxBackAttempts: Int = DEFAULT_MAX_BACK,
    /** LockApp attempts before giving up for this episode. */
    val maxLockAttempts: Int = DEFAULT_MAX_LOCK,
    /** An episode with no action for this long is over, even without a "left Shorts" signal. */
    val episodeTimeout: Duration = DEFAULT_EPISODE_TIMEOUT
) {
    companion object {
        val DEFAULT_DEBOUNCE: Duration = Duration.ofMillis(800)
        val DEFAULT_RECHECK: Duration = Duration.ofMillis(400)
        val DEFAULT_MAX_RECHECK: Duration = Duration.ofMillis(2_000)
        const val DEFAULT_MAX_BACK = 2
        const val DEFAULT_MAX_LOCK = 3
        val DEFAULT_EPISODE_TIMEOUT: Duration = Duration.ofSeconds(5)
    }
}

sealed interface HealthEvent {
    /** BACK ×N + HOME didn't leave Shorts: detection or actions may need a rules update. */
    data class EscalationExhausted(val packageName: String) : HealthEvent

    data class FingerprintUnavailable(val packageName: String) : HealthEvent
}

/**
 * Decides whether to act on the current window, with escalation and loop protection
 * (brief §3.3 "don't loop on actions", §5A). Single-threaded.
 */
class ActionDecider(private val config: EscalationConfig = EscalationConfig()) {
    private enum class Kind { Escalating, Lock }

    private data class Episode(
        val packageName: String,
        val kind: Kind,
        val reason: BlockReason,
        val attempts: Int,
        val lastActionAt: Duration,
        val exhausted: Boolean,
        /** How long to wait for an action to take effect before escalating. */
        val settle: Duration
    )

    data class Result(val decision: BlockDecision?, val health: HealthEvent? = null, val recheckIn: Duration? = null)

    private var episode: Episode? = null
    private var lastActionAt: Duration? = null

    /**
     * @param limitTriggered true when this very evaluation pushed the user over the limit
     *   (unseen Short at the limit, or the counted Short reached it with "lock at N").
     * @param channelBlocked true when a blocked channel is on screen (ADR-073): BACK, whatever the mode,
     *   unless a lock already wants more.
     */
    @Suppress("LongParameterList") // the event's time and lag travel together; a wrapper adds nothing
    fun decide(
        state: BlockingState,
        packageName: String,
        detection: Detection,
        limitTriggered: Boolean,
        now: Duration,
        lag: Duration = Duration.ZERO,
        channelBlocked: Boolean = false
    ): Result {
        val wanted =
            wanted(state, detection, limitTriggered)
                ?: (Kind.Escalating to BlockReason.ChannelBlocked).takeIf { channelBlocked }
        val ongoing = episode?.takeIf {
            it.packageName == packageName &&
                now.minus(it.lastActionAt) <= config.episodeTimeout
        }
        if (wanted == null) {
            if (episode?.packageName == packageName) episode = null
            return Result(null)
        }
        val (kind, reason) = wanted
        if (ongoing == null ||
            ongoing.kind != kind
        ) {
            return start(packageName, kind, reason, now, lag, bypassDebounce = ongoing != null)
        }
        return escalate(ongoing, now, lag)
    }

    fun reset() {
        episode = null
        lastActionAt = null
    }

    private fun wanted(
        state: BlockingState,
        detection: Detection,
        limitTriggered: Boolean
    ): Pair<Kind, BlockReason>? =
        when (state) {
            BlockingState.Active.AllShorts ->
                if (detection.isShort) Kind.Escalating to BlockReason.ShortBlocked else null

            is BlockingState.LockedOut ->
                when {
                    state.action == LimitAction.LockAllYouTube && detection.isYouTubeSurface ->
                        Kind.Lock to BlockReason.LockedOut

                    // Shorts-only locks, and Instagram Reels under "lock all of YouTube" (ADR-051).
                    detection.isShort -> Kind.Escalating to BlockReason.LockedOut

                    else -> null
                }

            is BlockingState.Active.Counting ->
                if (limitTriggered && detection.isShort) {
                    val lockAll = state.onLimit == LimitAction.LockAllYouTube && detection.isYouTubeSurface
                    val kind = if (lockAll) Kind.Lock else Kind.Escalating
                    kind to BlockReason.LimitReached
                } else {
                    null
                }

            // Allowance exhaustion becomes LockedOut once the domain persists the lock.
            is BlockingState.Active.Allowance,
            BlockingState.Off,
            BlockingState.OutsideSchedule,
            is BlockingState.Pending
            -> null
        }

    @Suppress("LongParameterList") // as decide()
    private fun start(
        packageName: String,
        kind: Kind,
        reason: BlockReason,
        now: Duration,
        lag: Duration,
        bypassDebounce: Boolean
    ): Result {
        val sinceLast = lastActionAt?.let { now.minus(it) }
        if (!bypassDebounce && sinceLast != null && sinceLast < config.debounce) {
            return Result(null, recheckIn = config.debounce.minus(sinceLast))
        }
        val action = if (kind == Kind.Lock) BlockAction.LockApp else BlockAction.Back
        val settle = settleFor(lag)
        episode =
            Episode(packageName, kind, reason, attempts = 1, lastActionAt = now, exhausted = false, settle = settle)
        lastActionAt = now
        return Result(BlockDecision(action, reason), recheckIn = settle)
    }

    private fun escalate(
        current: Episode,
        now: Duration,
        lag: Duration
    ): Result {
        if (current.exhausted) return Result(null)
        val since = now.minus(current.lastActionAt)
        if (since < current.settle) return Result(null, recheckIn = current.settle.minus(since))
        val attempts = current.attempts + 1
        val action =
            when (current.kind) {
                Kind.Lock -> if (attempts <= config.maxLockAttempts) BlockAction.LockApp else null

                Kind.Escalating ->
                    when {
                        attempts <= config.maxBackAttempts -> BlockAction.Back
                        attempts == config.maxBackAttempts + 1 -> BlockAction.Home
                        else -> null
                    }
            }
        if (action == null) {
            episode = current.copy(exhausted = true)
            return Result(null, health = HealthEvent.EscalationExhausted(current.packageName))
        }
        val settle = maxOf(current.settle, settleFor(lag))
        episode = current.copy(attempts = attempts, lastActionAt = now, settle = settle)
        lastActionAt = now
        return Result(BlockDecision(action, current.reason), recheckIn = settle)
    }

    /** The usual re-check, or twice the event lag on a slow phone (capped). */
    private fun settleFor(lag: Duration): Duration =
        maxOf(config.recheck, minOf(lag.multipliedBy(2), config.maxRecheck))
}
