package com.nakibul.hassan.reelsblocker.blocker.engine.url

import com.nakibul.hassan.reelsblocker.blocker.engine.rules.SafeRegex
import com.nakibul.hassan.reelsblocker.blocker.engine.rules.SiteUrlRule
import com.nakibul.hassan.reelsblocker.core.model.ShortsPlatform

/** Result of matching an address-bar string. Holds no URL text (privacy, brief §3.3). */
data class UrlMatch(
    /** The host belongs to the matcher's site (YouTube or Instagram). */
    val isSite: Boolean,
    val isShort: Boolean,
    /** The Short's (or Reel's) id, for in-memory hashing only; null when not a Short. */
    val shortId: String?,
    /** Which site matched; null when no site did. */
    val platform: ShortsPlatform? = null
) {
    companion object {
        val NONE = UrlMatch(isSite = false, isShort = false, shortId = null)
    }
}

/**
 * Structured matcher for what browsers show in the address bar: `m.youtube.com/shorts/ID`,
 * `https://www.instagram.com/reel/ID/`, `youtube.com` … (ADR-011, ADR-051). A URL is a Short only
 * if its host is one of the site's hosts *and* its path matches; regexes can't widen the host set.
 * A path prefix ending in "/" also matches the bare path ("/reels/" matches "/reels") but never a
 * longer word ("/reelsfan" is a profile).
 */
class ShortsUrlMatcher(rule: SiteUrlRule, val platform: ShortsPlatform = ShortsPlatform.YouTube) {
    private val hostSuffixes = rule.hostSuffixes.map { it.lowercase().trimStart('.') }
    private val pathPrefixes = rule.shortsPathPrefixes.map { it.lowercase() }
    private val patterns = rule.shortsUrlPatterns.map(SafeRegex::compile)

    /** Shorts-only HTML element ids, for browsers whose address bar shows only the host. */
    val webShortsIds: Set<String> = rule.webShortsIds.toSet()

    /** Every page of the site is short video (TikTok, ADR-059). */
    val wholeSite: Boolean = rule.wholeSite

    fun match(raw: String?): UrlMatch {
        val parts = parse(raw) ?: return UrlMatch.NONE
        val isSite = hostSuffixes.any { parts.host == it || parts.host.endsWith(".$it") }
        if (!isSite) return UrlMatch.NONE
        val lowerPath = parts.path.lowercase()
        val prefix =
            pathPrefixes.firstOrNull {
                lowerPath.startsWith(it) || (it.endsWith('/') && lowerPath == it.dropLast(1))
            }
        val byPattern = prefix == null && patterns.any { SafeRegex.containsMatch(it, parts.normalized) }
        if (prefix == null && !byPattern) {
            return UrlMatch(isSite = true, isShort = wholeSite, shortId = null, platform)
        }
        val id =
            prefix
                ?.let { parts.path.drop(it.length) }
                ?.takeWhile { it.isLetterOrDigit() || it == '-' || it == '_' }
                ?.takeIf { it.isNotEmpty() }
        // "/shorts/" or "/reels/" with no ID is the feed landing page: still the Shorts surface.
        return UrlMatch(isSite = true, isShort = true, shortId = id, platform)
    }

    private data class Parts(val host: String, val path: String, val normalized: String)

    private fun parse(raw: String?): Parts? {
        val trimmed = raw?.trim()?.take(SafeRegex.MAX_INPUT_LENGTH)
        if (trimmed.isNullOrEmpty() || trimmed.any { it.isWhitespace() }) return null
        val withoutScheme = trimmed.substringAfter("://", trimmed)
        val authorityEnd = withoutScheme.indexOfFirst { it == '/' || it == '?' || it == '#' }
        val authority = if (authorityEnd < 0) withoutScheme else withoutScheme.substring(0, authorityEnd)
        val host =
            authority
                .substringAfterLast('@')
                .substringBefore(':')
                .lowercase()
                .trimEnd('.')
        if (host.isEmpty() || !host.contains('.')) return null
        val rest = if (authorityEnd < 0) "" else withoutScheme.substring(authorityEnd)
        val path = rest.substringBefore('?').substringBefore('#').ifEmpty { "/" }
        return Parts(host = host, path = path, normalized = "https://$host$rest")
    }
}

/** Every site's matcher; the first site whose host matches decides. */
class SiteMatchers(val all: List<ShortsUrlMatcher>) {
    fun match(raw: String?): UrlMatch =
        all.firstNotNullOfOrNull { m -> m.match(raw).takeIf { it.isSite } } ?: UrlMatch.NONE

    /** The matcher whose host [raw] belongs to, if any. */
    fun siteFor(raw: String?): ShortsUrlMatcher? = all.firstOrNull { it.match(raw).isSite }
}
