package com.nakibul.hassan.reelsblocker.blocker.engine.url

import com.nakibul.hassan.reelsblocker.blocker.engine.rules.BundledRules
import com.nakibul.hassan.reelsblocker.blocker.engine.rules.SiteUrlRule
import com.nakibul.hassan.reelsblocker.core.model.ShortsPlatform
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import org.junit.jupiter.params.provider.ValueSource

class ShortsUrlMatcherTest {
    private val matcher = ShortsUrlMatcher(BundledRules.load().youtube)

    @ParameterizedTest
    @CsvSource(
        "m.youtube.com/shorts/fJOxeqHX6BQ, fJOxeqHX6BQ",
        "https://www.youtube.com/shorts/abc_DEF-123, abc_DEF-123",
        "youtube.com/shorts/abc123?feature=share, abc123",
        "HTTPS://M.YOUTUBE.COM/SHORTS/AbC123, AbC123",
        "https://youtube.com/shorts/abc123#t=3, abc123",
        "https://music.youtube.com/shorts/abc123, abc123",
        "http://www.youtube.com:443/shorts/abc123, abc123",
        "  m.youtube.com/shorts/abc123  , abc123",
        "https://www.youtube-nocookie.com/shorts/xyz789, xyz789"
    )
    fun `Shorts URLs are matched and their ID extracted`(
        url: String,
        id: String
    ) {
        assertEquals(
            UrlMatch(isSite = true, isShort = true, shortId = id, platform = ShortsPlatform.YouTube),
            matcher.match(url)
        )
    }

    @Test
    fun `the Shorts feed landing page is a Short surface without an ID`() {
        assertEquals(
            UrlMatch(isSite = true, isShort = true, shortId = null, platform = ShortsPlatform.YouTube),
            matcher.match("m.youtube.com/shorts")
        )
        assertEquals(
            UrlMatch(isSite = true, isShort = true, shortId = null, platform = ShortsPlatform.YouTube),
            matcher.match("m.youtube.com/shorts/")
        )
    }

    @ParameterizedTest
    @ValueSource(
        strings = [
            "m.youtube.com/watch?v=jNQXAC9IVRw", "m.youtube.com", "https://www.youtube.com/",
            "youtube.com/@channel/shorts", "youtube.com/results?search_query=shorts"
        ]
    )
    fun `normal YouTube pages are YouTube but not Shorts`(url: String) {
        val match = matcher.match(url)
        assertTrue(match.isSite)
        assertFalse(match.isShort)
    }

    @ParameterizedTest
    @ValueSource(
        strings = [
            "notyoutube.com/shorts/abc", "youtube.com.evil.com/shorts/abc", "https://evil.com/youtube.com/shorts/abc",
            "evil.com/?u=youtube.com/shorts/abc", "localhost", "search youtube shorts", "", "   ",
            "https://user@evil.com/shorts/abc"
        ]
    )
    fun `other sites and search text are not YouTube`(url: String) {
        assertEquals(UrlMatch.NONE, matcher.match(url))
    }

    @Test
    fun `null input is no match`() {
        assertEquals(UrlMatch.NONE, matcher.match(null))
    }

    @Test
    fun `userinfo before a YouTube host is handled`() {
        assertTrue(matcher.match("https://someone@m.youtube.com/shorts/abc123").isShort)
    }

    @Test
    fun `extra validated patterns can match only on YouTube hosts`() {
        val custom =
            ShortsUrlMatcher(
                SiteUrlRule(
                    listOf("youtube.com"),
                    listOf("/shorts/"),
                    shortsUrlPatterns = listOf("""/reel/[a-z0-9]+""")
                )
            )
        assertEquals(
            UrlMatch(isSite = true, isShort = true, shortId = null, platform = ShortsPlatform.YouTube),
            custom.match("youtube.com/reel/abc")
        )
        assertEquals(UrlMatch.NONE, custom.match("evil.com/reel/abc"))
    }
}
