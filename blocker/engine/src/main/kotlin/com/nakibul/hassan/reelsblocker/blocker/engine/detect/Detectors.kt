package com.nakibul.hassan.reelsblocker.blocker.engine.detect

import com.nakibul.hassan.reelsblocker.blocker.engine.rules.APP_SCREEN_DETECTOR_ID
import com.nakibul.hassan.reelsblocker.blocker.engine.rules.AppTarget
import com.nakibul.hassan.reelsblocker.blocker.engine.rules.BROWSER_URL_DETECTOR_ID
import com.nakibul.hassan.reelsblocker.blocker.engine.rules.BrowserTarget
import com.nakibul.hassan.reelsblocker.blocker.engine.rules.FingerprintRule
import com.nakibul.hassan.reelsblocker.blocker.engine.rules.FingerprintStrength
import com.nakibul.hassan.reelsblocker.blocker.engine.rules.FingerprintTransform
import com.nakibul.hassan.reelsblocker.blocker.engine.rules.SignalKind
import com.nakibul.hassan.reelsblocker.blocker.engine.rules.TargetRule
import com.nakibul.hassan.reelsblocker.blocker.engine.rules.TextSource
import com.nakibul.hassan.reelsblocker.blocker.engine.rules.appPlatform
import com.nakibul.hassan.reelsblocker.blocker.engine.rules.fullViewId
import com.nakibul.hassan.reelsblocker.blocker.engine.screen.ScreenQuery
import com.nakibul.hassan.reelsblocker.core.model.ShortsPlatform

/**
 * Weighted multi-signal scoring for native apps: YouTube clients and Instagram (brief §5.0,
 * ADR-051). Signals are checked in descending weight and evaluation stops as soon as the outcome is
 * decided, keeping the hot path to a handful of view-ID lookups.
 */
object AppScreenDetector : ShortsDetector {
    override val id: String = APP_SCREEN_DETECTOR_ID

    override fun detect(
        target: TargetRule,
        query: ScreenQuery,
        context: DetectionContext
    ): Detection? {
        if (target !is AppTarget) return null
        val ordered = target.signals.withIndex().sortedByDescending { it.value.weight }
        var remainingWeight = target.signals.sumOf { it.weight }
        var score = 0.0
        var mask = 0L
        for ((index, signal) in ordered) {
            if (score >= target.threshold || score + remainingWeight < target.threshold) break
            remainingWeight -= signal.weight
            val viewId = fullViewId(target.packageName, signal.value)
            val matched =
                when (signal.kind) {
                    SignalKind.VIEW_ID -> query.hasViewId(viewId)

                    SignalKind.DESCRIPTION -> query.hasDescription(signal.value)

                    SignalKind.ANY_SCREEN -> true

                    SignalKind.CONTENT_DESC_CONTAINS ->
                        query
                            .readText(viewId, TextSource.CONTENT_DESC)
                            ?.contains(signal.contains.orEmpty(), ignoreCase = true) == true
                }
            if (matched) {
                score += signal.weight
                if (index < Long.SIZE_BITS) mask = mask or (1L shl index)
            }
        }
        val isShort = score >= target.threshold
        val fingerprint = if (isShort) target.fingerprint?.let { read(it, target, query, context) } else null
        val platform = appPlatform(target.packageName)
        return Detection(
            isShort = isShort,
            // "Lock all of YouTube" never locks Instagram or Facebook: only their Reels are blocked (ADR-051).
            isYouTubeSurface = platform == ShortsPlatform.YouTube,
            platform = platform,
            score = score,
            fingerprint = fingerprint,
            fingerprintExpected = isShort && target.fingerprint != null,
            matchedSignals = mask,
            eachSwipeIsAShort = target.eachSwipeIsAShort
        )
    }

    private fun read(
        rule: FingerprintRule,
        target: AppTarget,
        query: ScreenQuery,
        context: DetectionContext
    ): Fingerprint? {
        val raw =
            rule.descriptionContains?.let(query::findDescription)
                ?: rule.viewId.takeIf {
                    it.isNotEmpty()
                }?.let { query.readText(fullViewId(target.packageName, it), rule.source) }
                ?: return null
        val material =
            when (rule.transform) {
                FingerprintTransform.NONE -> raw

                FingerprintTransform.TRAILING_NUMBERS ->
                    NUMBERS
                        .findAll(raw)
                        .map { it.value }
                        .toList()
                        .takeLast(rule.keepLastNumbers)
                        .takeIf { it.size == rule.keepLastNumbers }
                        ?.joinToString(":")
            } ?: return null
        return Fingerprint(context.fingerprinter.hash(material), rule.strength)
    }

    private val NUMBERS = Regex("""\d+""")
}

/** Reads the browser address bar and matches it against the Shorts and Reels URL rules (brief §5.2). */
object BrowserUrlDetector : ShortsDetector {
    override val id: String = BROWSER_URL_DETECTOR_ID

    override fun detect(
        target: TargetRule,
        query: ScreenQuery,
        context: DetectionContext
    ): Detection? {
        if (target !is BrowserTarget) return null
        val text =
            target.urlBarIds.firstNotNullOfOrNull { id ->
                val full = fullViewId(target.packageName, id)
                query.readText(full, TextSource.TEXT) ?: query.readText(full, TextSource.CONTENT_DESC)
            } ?: target.urlBarTags.takeIf { it.isNotEmpty() }?.let { query.findTaggedText(it.toSet()) }
                ?: query.findEditableText(::looksLikeShortsSite)
                ?: return null
        val address = addressBarUrl(text)
        if (isBareHost(address)) return bareHostDetection(address, query, context)
        val match = context.sites.match(address)
        return Detection(
            isShort = match.isShort,
            isYouTubeSurface = match.platform == ShortsPlatform.YouTube,
            platform = match.platform,
            score = if (match.isShort) 1.0 else 0.0,
            fingerprint = match.shortId?.let {
                Fingerprint(context.fingerprinter.hash(it), FingerprintStrength.STRONG)
            },
            fingerprintExpected = false
        )
    }
}

/**
 * Cheap pre-filter for the address-bar fallback; the structured URL matcher still decides. Keeps the
 * fallback from returning, say, a search box with unrelated text.
 */
internal fun looksLikeShortsSite(text: String): Boolean =
    text.contains("youtu", ignoreCase = true) ||
        text.contains("instagram", ignoreCase = true) ||
        text.contains("facebook", ignoreCase = true) ||
        text.contains("tiktok", ignoreCase = true) ||
        text.contains("douyin", ignoreCase = true)

/**
 * The URL part of an address-bar text. Chrome 158 appends status text to the field's accessible
 * text on some pages, e.g. "m.youtube.com/shorts/abc. Connection is not secure" (device-verified on a
 * Pixel 4a, 2026-12-01). A URL never contains whitespace, so the first token is the URL; a trailing
 * sentence period is dropped.
 */
internal fun addressBarUrl(text: String): String =
    text.trim { it.isWhitespace() || it == '\u200E' || it == '\u200F' }.substringBefore(' ').trimEnd('.', ',', ';')

/**
 * Address bars that show only the host (Edge, Samsung Browser): when it is a known site's host, that
 * site's Shorts-only element ids decide. No id means no fingerprint, so revisits can't be told apart.
 */
private fun bareHostDetection(
    address: String,
    query: ScreenQuery,
    context: DetectionContext
): Detection {
    val site = context.sites.siteFor(address)
    val ids = site?.webShortsIds.orEmpty()
    // TikTok's whole site is short video, so its bare host is enough (ADR-059).
    val isShort = site?.wholeSite == true || (ids.isNotEmpty() && query.hasWebElementId(ids))
    return Detection(
        isShort = isShort,
        isYouTubeSurface = site?.platform == ShortsPlatform.YouTube,
        platform = site?.platform,
        score = if (isShort) 1.0 else 0.0,
        fingerprint = null,
        fingerprintExpected = false
    )
}

/**
 * True when an address bar shows only a host, as Samsung Browser does by default
 * ("m.youtube.com", sometimes with a left-to-right mark in front; device-verified 2026-12-02).
 */
internal fun isBareHost(address: String): Boolean {
    val host = address.trim { it.isWhitespace() || it == '\u200E' || it == '\u200F' }.substringAfter("://")
    return host.isNotEmpty() && host.none { it == '/' || it == '?' || it == '#' }
}
