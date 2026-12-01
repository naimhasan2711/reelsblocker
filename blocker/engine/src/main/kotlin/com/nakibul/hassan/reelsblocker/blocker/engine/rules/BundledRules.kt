package com.nakibul.hassan.reelsblocker.blocker.engine.rules

import com.nakibul.hassan.reelsblocker.core.common.result.Outcome

/**
 * Rules shipped inside the app (brief §5.4): the fallback whenever no newer verified rule set is
 * available. Phase 4 adds an Ed25519 signature next to this file.
 */
object BundledRules {
    const val RESOURCE_PATH = "/rules/default-rules.json"

    fun text(): String =
        checkNotNull(BundledRules::class.java.getResourceAsStream(RESOURCE_PATH)) { "bundled rules missing" }
            .bufferedReader(Charsets.UTF_8)
            .use { it.readText() }

    /** Bundled rules are part of the build, so failing to load them is a programming error. */
    fun load(appVersionCode: Int = Int.MAX_VALUE): DetectionRuleSet =
        when (val outcome = RuleSetLoader.parse(text(), appVersionCode)) {
            is Outcome.Success -> outcome.value
            is Outcome.Failure -> error("bundled rules invalid: ${outcome.error}")
        }
}
