package com.nakibul.hassan.reelsblocker.blocker.engine.detect

import com.nakibul.hassan.reelsblocker.blocker.engine.rules.DetectionRuleSet
import com.nakibul.hassan.reelsblocker.blocker.engine.screen.ScreenQuery
import com.nakibul.hassan.reelsblocker.blocker.engine.url.YouTubeUrlMatcher

/** Routes a window to the detector its rule names, honoring kill switches (brief §5.4). */
class DetectionEngine(
    val ruleSet: DetectionRuleSet,
    fingerprinter: ShortFingerprinter,
    detectors: List<ShortsDetector> = DEFAULT_DETECTORS
) {
    private val byId = detectors.associateBy { it.id }
    private val context = DetectionContext(YouTubeUrlMatcher(ruleSet.youtube), fingerprinter)

    fun evaluate(
        packageName: String,
        query: ScreenQuery
    ): Detection? {
        val target = ruleSet.targetFor(packageName) ?: return null
        if (target.detector in ruleSet.disabledDetectors) return null
        val detector = byId[target.detector] ?: return null
        return detector.detect(target, query, context)
    }

    companion object {
        val DEFAULT_DETECTORS: List<ShortsDetector> = listOf(AppScreenDetector, BrowserUrlDetector)
    }
}
