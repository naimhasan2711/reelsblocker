package com.nakibul.hassan.reelsblocker.blocker.engine.action

import com.nakibul.hassan.reelsblocker.blocker.engine.screen.EventKind
import com.nakibul.hassan.reelsblocker.blocker.engine.screen.ScreenEvent
import java.time.Duration

/**
 * Per-package throttle for noisy `TYPE_WINDOW_CONTENT_CHANGED` events (brief §3.3: ≥ 250 ms).
 * Window-state changes, scrolls (needed for counting) and engine re-checks always pass.
 */
class EventThrottle(private val contentInterval: Duration = DEFAULT_CONTENT_INTERVAL) {
    companion object {
        val DEFAULT_CONTENT_INTERVAL: Duration = Duration.ofMillis(250)
    }

    private val lastContent = HashMap<String, Duration>()

    fun allow(event: ScreenEvent): Boolean {
        if (event.kind != EventKind.WINDOW_CONTENT_CHANGED) {
            if (event.kind == EventKind.WINDOW_STATE_CHANGED) lastContent[event.packageName] = event.at
            return true
        }
        val last = lastContent[event.packageName]
        if (last != null && event.at.minus(last) < contentInterval) return false
        lastContent[event.packageName] = event.at
        return true
    }

    fun reset() = lastContent.clear()
}
