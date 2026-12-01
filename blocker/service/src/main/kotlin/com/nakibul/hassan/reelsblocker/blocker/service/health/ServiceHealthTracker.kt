package com.nakibul.hassan.reelsblocker.blocker.service.health

import java.time.Duration
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/** Runtime facts only the running service knows. Exposed to the UI through the health repository. */
data class ServiceRuntime(
    val running: Boolean = false,
    val escalationFailures: Int = 0,
    val evaluationP95: Duration? = null
) {
    val detectionNeedsUpdate: Boolean get() = escalationFailures >= ESCALATION_FAILURE_THRESHOLD

    private companion object {
        const val ESCALATION_FAILURE_THRESHOLD = 2
    }
}

/**
 * Collects service liveness, escalation failures (brief §3.3 "detection may need update") and the
 * event-evaluation latency budget (p95 < 5 ms, brief §3.3/§7) in a small ring buffer.
 */
@Singleton
class ServiceHealthTracker
@Inject
constructor() {
    private val state = MutableStateFlow(ServiceRuntime())
    val runtime: StateFlow<ServiceRuntime> = state.asStateFlow()

    private val samples = LongArray(WINDOW)
    private var sampleCount = 0
    private var total = 0L
    private var next = 0

    fun onConnected() = state.update { it.copy(running = true) }

    fun onDisconnected() = state.update { it.copy(running = false) }

    fun onEscalationExhausted() = state.update { it.copy(escalationFailures = it.escalationFailures + 1) }

    /** New rules may fix detection; start counting failures again. */
    fun onRulesChanged() = state.update { it.copy(escalationFailures = 0) }

    @Synchronized
    fun recordEvaluation(nanos: Long) {
        samples[next] = nanos
        next = (next + 1) % WINDOW
        if (sampleCount < WINDOW) sampleCount++
        total++
        if (total % PUBLISH_EVERY == 0L) {
            val sorted = samples.copyOf(sampleCount).sorted()
            val p95 = sorted[((sorted.size - 1) * P95).toInt()]
            state.update { it.copy(evaluationP95 = Duration.ofNanos(p95)) }
        }
    }

    private companion object {
        const val WINDOW = 200
        const val PUBLISH_EVERY = 20
        const val P95 = 0.95
    }
}
