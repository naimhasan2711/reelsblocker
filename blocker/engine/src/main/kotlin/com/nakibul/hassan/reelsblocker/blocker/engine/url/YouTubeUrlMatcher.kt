package com.nakibul.hassan.reelsblocker.blocker.engine.url

import com.nakibul.hassan.reelsblocker.blocker.engine.rules.SafeRegex
import com.nakibul.hassan.reelsblocker.blocker.engine.rules.YouTubeUrlRule

/** Result of matching an address-bar string. Holds no URL text (privacy, brief §3.3). */
data class UrlMatch(
    val isYouTube: Boolean,
    val isShort: Boolean,
    /** The Short's video ID, for in-memory hashing only; null when not a Short. */
    val shortId: String?
) {
    companion object {
        val NONE = UrlMatch(isYouTube = false, isShort = false, shortId = null)
    }
}

/**
 * Structured matcher for what browsers show in the address bar: `m.youtube.com/shorts/ID`,
 * `https://www.youtube.com/shorts/ID?feature=share`, `youtube.com` … (ADR-011). A URL is a Short
 * only if its host is a YouTube host *and* its path matches; regexes can't widen the host set.
 */
class YouTubeUrlMatcher(rule: YouTubeUrlRule) {
    private val hostSuffixes = rule.hostSuffixes.map { it.lowercase().trimStart('.') }
    private val pathPrefixes = rule.shortsPathPrefixes.map { it.lowercase() }
    private val patterns = rule.shortsUrlPatterns.map(SafeRegex::compile)

    /** Shorts-only HTML element ids, for browsers whose address bar shows only the host. */
    val webShortsIds: Set<String> = rule.webShortsIds.toSet()

    fun match(raw: String?): UrlMatch {
        val parts = parse(raw) ?: return UrlMatch.NONE
        val isYouTube = hostSuffixes.any { parts.host == it || parts.host.endsWith(".$it") }
        if (!isYouTube) return UrlMatch.NONE
        val lowerPath = parts.path.lowercase()
        val prefix = pathPrefixes.firstOrNull { lowerPath.startsWith(it) }
        val byPattern = prefix == null && patterns.any { SafeRegex.containsMatch(it, parts.normalized) }
        if (prefix == null && !byPattern) return UrlMatch(isYouTube = true, isShort = false, shortId = null)
        val id =
            prefix
                ?.let { parts.path.substring(it.length) }
                ?.takeWhile { it.isLetterOrDigit() || it == '-' || it == '_' }
                ?.takeIf { it.isNotEmpty() }
        // "/shorts/" with no ID is the Shorts feed landing page: still the Shorts surface.
        return UrlMatch(isYouTube = true, isShort = true, shortId = id)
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
