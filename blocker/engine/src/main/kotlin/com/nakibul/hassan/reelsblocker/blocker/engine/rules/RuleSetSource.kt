package com.nakibul.hassan.reelsblocker.blocker.engine.rules

import kotlinx.coroutines.flow.StateFlow

/**
 * The currently active, verified rule set. Starts with the bundled rules; Phase 6 swaps in newer
 * signed remote rules atomically (brief §5.4).
 */
interface RuleSetSource {
    val rules: StateFlow<DetectionRuleSet>
}
