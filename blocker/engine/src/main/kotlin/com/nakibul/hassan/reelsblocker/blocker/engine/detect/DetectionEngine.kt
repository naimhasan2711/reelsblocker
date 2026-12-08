package com.nakibul.hassan.reelsblocker.blocker.engine.detect

import com.nakibul.hassan.reelsblocker.blocker.engine.rules.DetectionRuleSet
import com.nakibul.hassan.reelsblocker.blocker.engine.screen.ScreenQuery
import com.nakibul.hassan.reelsblocker.blocker.engine.url.ShortsUrlMatcher
import com.nakibul.hassan.reelsblocker.blocker.engine.url.SiteMatchers
import com.nakibul.hassan.reelsblocker.core.model.ShortsPlatform

/** Routes a window to the detector its rule names, honoring kill switches (brief §5.4). */
class DetectionEngine(
    val ruleSet: DetectionRuleSet,
    fingerprinter: ShortFingerprinter,
    detectors: List<ShortsDetector> = DEFAULT_DETECTORS
) {
    private val byId = detectors.associateBy { it.id }
    private val context = DetectionContext(siteMatchers(ruleSet), fingerprinter)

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
        /** YouTube first, then Instagram, Facebook and TikTok when the rules define them. */
        fun siteMatchers(ruleSet: DetectionRuleSet): SiteMatchers =
            SiteMatchers(
                listOfNotNull(
                    ShortsUrlMatcher(ruleSet.youtube, ShortsPlatform.YouTube),
                    ruleSet.instagram?.let { ShortsUrlMatcher(it, ShortsPlatform.Instagram) },
                    ruleSet.facebook?.let { ShortsUrlMatcher(it, ShortsPlatform.Facebook) },
                    ruleSet.tiktok?.let { ShortsUrlMatcher(it, ShortsPlatform.TikTok) }
                )
            )

        val DEFAULT_DETECTORS: List<ShortsDetector> = listOf(AppScreenDetector, BrowserUrlDetector)
    }
}
