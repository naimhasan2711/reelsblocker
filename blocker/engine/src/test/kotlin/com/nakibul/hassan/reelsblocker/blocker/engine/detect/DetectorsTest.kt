package com.nakibul.hassan.reelsblocker.blocker.engine.detect

import com.nakibul.hassan.reelsblocker.blocker.engine.rules.AppTarget
import com.nakibul.hassan.reelsblocker.blocker.engine.rules.BrowserTarget
import com.nakibul.hassan.reelsblocker.blocker.engine.rules.BundledRules
import com.nakibul.hassan.reelsblocker.blocker.engine.rules.FingerprintRule
import com.nakibul.hassan.reelsblocker.blocker.engine.rules.FingerprintStrength
import com.nakibul.hassan.reelsblocker.blocker.engine.rules.FingerprintTransform
import com.nakibul.hassan.reelsblocker.blocker.engine.rules.Signal
import com.nakibul.hassan.reelsblocker.blocker.engine.rules.SignalKind
import com.nakibul.hassan.reelsblocker.blocker.engine.rules.TextSource
import com.nakibul.hassan.reelsblocker.core.model.ShortsPlatform
import com.nakibul.hassan.reelsblocker.core.testing.FakeScreenQuery
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class DetectorsTest {
    private val pkg = "com.google.android.youtube"
    private val context = DetectionContext(DetectionEngine.siteMatchers(BundledRules.load()), ShortFingerprinter())

    private fun id(short: String) = "$pkg:id/$short"

    private val target =
        AppTarget(
            packageName = pkg,
            signals =
                listOf(
                    Signal(SignalKind.VIEW_ID, "low", 0.3),
                    Signal(SignalKind.VIEW_ID, "high", 1.0),
                    Signal(SignalKind.CONTENT_DESC_CONTAINS, "label", 0.6, contains = "shorts")
                ),
            threshold = 0.8
        )

    @Test
    fun `stops after the strongest signal already decides`() {
        val query = FakeScreenQuery(viewIds = setOf(id("high")))
        val detection = checkNotNull(AppScreenDetector.detect(target, query, context))
        assertTrue(detection.isShort)
        assertEquals(1, query.lookups)
        assertEquals(1L shl 1, detection.matchedSignals)
    }

    @Test
    fun `stops when the threshold can no longer be reached`() {
        val query = FakeScreenQuery()
        val detection = checkNotNull(AppScreenDetector.detect(target, query, context))
        assertFalse(detection.isShort)
        assertEquals(2, query.lookups) // high, then label; low alone can't reach 0.8
        assertNull(detection.fingerprint)
        assertFalse(detection.fingerprintExpected)
    }

    @Test
    fun `weaker signals add up, content description match is case-insensitive`() {
        val query =
            FakeScreenQuery(viewIds = setOf(id("low")), descriptions = mapOf(id("label") to "Open SHORTS player"))
        val detection = checkNotNull(AppScreenDetector.detect(target, query, context))
        assertTrue(detection.isShort)
        assertEquals(0.9, detection.score, 1e-9)
    }

    @Test
    fun `fingerprint transforms`() {
        val trailing =
            FingerprintRule("bar", TextSource.CONTENT_DESC, FingerprintTransform.TRAILING_NUMBERS, keepLastNumbers = 2)
        val withFp = target.copy(fingerprint = trailing)
        val a =
            FakeScreenQuery(
                viewIds = setOf(id("high")),
                descriptions = mapOf(id("bar") to "0 minutes 3 seconds of 0 minutes 48 seconds")
            )
        val b =
            FakeScreenQuery(
                viewIds = setOf(id("high")),
                descriptions = mapOf(id("bar") to "0 minutes 9 seconds of 0 minutes 48 seconds")
            )
        val fpA = AppScreenDetector.detect(withFp, a, context)?.fingerprint
        assertNotNull(fpA)
        assertEquals(fpA, AppScreenDetector.detect(withFp, b, context)?.fingerprint) // elapsed time ignored

        val tooFewNumbers =
            FakeScreenQuery(viewIds = setOf(id("high")), descriptions = mapOf(id("bar") to "48 seconds"))
        assertNull(AppScreenDetector.detect(withFp, tooFewNumbers, context)?.fingerprint)

        val raw = target.copy(
            fingerprint = FingerprintRule("title", TextSource.TEXT, strength = FingerprintStrength.STRONG)
        )
        val titled = FakeScreenQuery(viewIds = setOf(id("high")), texts = mapOf(id("title") to "anything"))
        assertEquals(FingerprintStrength.STRONG, AppScreenDetector.detect(raw, titled, context)?.fingerprint?.strength)
    }

    @Test
    fun `detectors ignore targets of the wrong type`() {
        val browser = BrowserTarget("com.android.chrome", listOf("url_bar"))
        assertNull(AppScreenDetector.detect(browser, FakeScreenQuery(), context))
        assertNull(BrowserUrlDetector.detect(target, FakeScreenQuery(), context))
    }

    @Test
    fun `browser detector tries each address bar id in order`() {
        val browser = BrowserTarget("org.example.browser", listOf("primary_bar", "fallback_bar"))
        val query =
            FakeScreenQuery(texts = mapOf("org.example.browser:id/fallback_bar" to "m.youtube.com/shorts/abc123"))
        val detection = checkNotNull(BrowserUrlDetector.detect(browser, query, context))
        assertTrue(detection.isShort)
        assertEquals(1.0, detection.score)
        val other = FakeScreenQuery(texts = mapOf("org.example.browser:id/primary_bar" to "news.example.com"))
        val notYouTube = checkNotNull(BrowserUrlDetector.detect(browser, other, context))
        assertFalse(notYouTube.isYouTubeSurface)
        assertEquals(0.0, notYouTube.score)
    }

    @Test
    fun `unknown address bar ids fall back to an editable native field with a YouTube URL`() {
        val browser = BrowserTarget("org.example.browser", listOf("renamed_bar"))
        val query = FakeScreenQuery(editableTexts = listOf("search the web", "youtube.com/shorts/xyz789"))
        val detection = checkNotNull(BrowserUrlDetector.detect(browser, query, context))
        assertTrue(detection.isShort)
        assertNotNull(detection.fingerprint)
        // Nothing YouTube-like on screen: no detection at all, so nothing is blocked.
        assertNull(
            BrowserUrlDetector.detect(browser, FakeScreenQuery(editableTexts = listOf("search the web")), context)
        )
        assertTrue(looksLikeShortsSite("https://YOUTU.be/abc"))
        assertTrue(looksLikeShortsSite("instagram.com/reel/abc"))
        assertFalse(looksLikeShortsSite("example.com"))
    }

    @Test
    fun `address bar status text appended by Chrome is ignored`() {
        val browser = BrowserTarget("com.android.chrome", listOf("url_bar"))
        val chrome158 = "m.youtube.com/shorts/dQw4w9WgXcQ. Connection is not secure"
        val query = FakeScreenQuery(texts = mapOf("com.android.chrome:id/url_bar" to chrome158))
        val detection = checkNotNull(BrowserUrlDetector.detect(browser, query, context))
        assertTrue(detection.isShort)
        assertEquals("m.youtube.com/watch?v=x", addressBarUrl("  m.youtube.com/watch?v=x. Secure "))
        val video =
            FakeScreenQuery(
                texts = mapOf("com.android.chrome:id/url_bar" to "m.youtube.com/watch?v=abc. Connection is not secure")
            )
        assertFalse(checkNotNull(BrowserUrlDetector.detect(browser, video, context)).isShort)
    }

    @Test
    fun `Firefox compose address bar is read through its test tag`() {
        val firefox =
            BrowserTarget("org.mozilla.firefox", listOf("mozac_browser_toolbar_url_view"), listOf("ADDRESSBAR_URL_BOX"))
        // Firefox 160 puts the URL in the description, with a leading space and a hint after it.
        val query =
            FakeScreenQuery(
                taggedTexts = mapOf(
                    "ADDRESSBAR_URL_BOX" to " m.youtube.com/shorts/6U3rUyhJD8I. Search or enter address"
                )
            )
        assertTrue(checkNotNull(BrowserUrlDetector.detect(firefox, query, context)).isShort)
        val described =
            FakeScreenQuery(
                descriptions = mapOf(
                    "org.mozilla.firefox:id/mozac_browser_toolbar_url_view" to "m.youtube.com/shorts/abc"
                )
            )
        assertTrue(checkNotNull(BrowserUrlDetector.detect(firefox, described, context)).isShort)
    }

    @Test
    fun `bare host address bars fall back to Shorts-only page element ids`() {
        val edge = BrowserTarget("com.microsoft.emmx", listOf("url_bar"))
        val bar = mapOf("com.microsoft.emmx:id/url_bar" to "\u200Em.youtube.com")
        val short =
            FakeScreenQuery(texts = bar, webElementIds = setOf("app", "player-shorts-container", "movie_player"))
        val shortDetection = checkNotNull(BrowserUrlDetector.detect(edge, short, context))
        assertTrue(shortDetection.isShort)
        assertNull(shortDetection.fingerprint)
        val video = FakeScreenQuery(texts = bar, webElementIds = setOf("app", "movie_player", "watch7-content"))
        val videoDetection = checkNotNull(BrowserUrlDetector.detect(edge, video, context))
        assertFalse(videoDetection.isShort)
        assertTrue(videoDetection.isYouTubeSurface)
        val other =
            FakeScreenQuery(
                texts = mapOf("com.microsoft.emmx:id/url_bar" to "news.example.com"),
                webElementIds = setOf("shorts-video")
            )
        assertFalse(checkNotNull(BrowserUrlDetector.detect(edge, other, context)).isShort)
        assertTrue(
            isBareHost("m.youtube.com") && isBareHost("\u200Eyoutube.com") && isBareHost("https://m.youtube.com")
        )
        assertFalse(isBareHost("m.youtube.com/shorts/x") || isBareHost("youtube.com?x=1") || isBareHost(""))
    }

    @Test
    fun `instagram reels in a browser are shorts tagged with the instagram platform`() {
        val browser = BrowserTarget("com.android.chrome", listOf("url_bar"))
        fun detect(url: String) =
            checkNotNull(
                BrowserUrlDetector.detect(
                    browser,
                    FakeScreenQuery(texts = mapOf("com.android.chrome:id/url_bar" to url)),
                    context
                )
            )
        val reel = detect("https://www.instagram.com/reel/C1a2B3c4D5e/?igsh=x")
        assertTrue(reel.isShort)
        assertFalse(reel.isYouTubeSurface)
        assertEquals(ShortsPlatform.Instagram, reel.platform)
        assertNotNull(reel.fingerprint)
        assertTrue(detect("instagram.com/reels/").isShort)
        assertTrue(detect("m.instagram.com/reels").isShort)
        // The feed, a profile named like the tab, and Stories stay usable.
        assertFalse(detect("instagram.com/").isShort)
        assertFalse(detect("instagram.com/reelsfan/").isShort)
        assertFalse(detect("instagram.com/stories/someone/123/").isShort)
        assertEquals(ShortsPlatform.YouTube, detect("m.youtube.com/shorts/abc").platform)
        // Look-alike hosts are not Instagram.
        assertNull(detect("instagram.com.evil.example/reel/abc").platform)
    }

    @Test
    fun `the instagram reels viewer is a short but never a youtube surface`() {
        val rules = BundledRules.load()
        val ig = "com.instagram.android"
        val instagram = checkNotNull(rules.targetFor(ig))
        val viewer =
            FakeScreenQuery(
                viewIds = setOf("$ig:id/clips_viewer_view_pager", "$ig:id/root_clips_layout"),
                descriptions = mapOf("$ig:id/clips_author_username" to "someone")
            )
        val reels = checkNotNull(AppScreenDetector.detect(instagram, viewer, context))
        assertTrue(reels.isShort)
        assertFalse(reels.isYouTubeSurface)
        assertEquals(ShortsPlatform.Instagram, reels.platform)
        val feed =
            FakeScreenQuery(viewIds = setOf("$ig:id/feed_tab", "$ig:id/reels_tray_container", "$ig:id/clips_tab"))
        assertFalse(checkNotNull(AppScreenDetector.detect(instagram, feed, context)).isShort)
    }

    @Test
    fun `facebook reels are found by their exact screen label, never by a word inside another label`() {
        val rules = BundledRules.load()
        val facebook = checkNotNull(rules.targetFor("com.facebook.katana"))
        val viewer =
            FakeScreenQuery(
                visibleDescriptions = listOf("Reel", "Tap to show video controls", "View Example Creator's reels")
            )
        val reel = checkNotNull(AppScreenDetector.detect(facebook, viewer, context))
        assertTrue(reel.isShort)
        assertFalse(reel.isYouTubeSurface)
        assertEquals(ShortsPlatform.Facebook, reel.platform)
        assertNotNull(reel.fingerprint)
        // Feed, tab bar and a profile's "reels" link: the word appears, the exact label does not.
        val feed =
            FakeScreenQuery(
                visibleDescriptions =
                    listOf("Reels, tab 2 of 5", "Reels", "View Example Creator's reels", "Tap to show video controls")
            )
        assertFalse(checkNotNull(AppScreenDetector.detect(facebook, feed, context)).isShort)
    }

    @Test
    fun `facebook reels in a browser are shorts tagged with the facebook platform`() {
        val browser = BrowserTarget("com.android.chrome", listOf("url_bar"))
        fun detect(url: String) =
            checkNotNull(
                BrowserUrlDetector.detect(
                    browser,
                    FakeScreenQuery(texts = mapOf("com.android.chrome:id/url_bar" to url)),
                    context
                )
            )
        val reel = detect("https://www.facebook.com/reel/1234567890")
        assertTrue(reel.isShort)
        assertEquals(ShortsPlatform.Facebook, reel.platform)
        assertTrue(detect("m.facebook.com/reels/").isShort)
        assertFalse(detect("facebook.com/").isShort)
        assertFalse(detect("facebook.com/watch/?v=1").isShort)
        assertNull(detect("facebook.com.evil.example/reel/1").platform)
    }

    @Test
    fun `every tiktok and douyin screen is a short, and tiktok sites are blocked whole`() {
        val rules = BundledRules.load()
        listOf("com.zhiliaoapp.musically", "com.ss.android.ugc.trill", "com.ss.android.ugc.aweme.lite").forEach { pkg ->
            val target = checkNotNull(rules.targetFor(pkg))
            val detection = checkNotNull(AppScreenDetector.detect(target, FakeScreenQuery(), context))
            assertTrue(detection.isShort, pkg)
            assertFalse(detection.isYouTubeSurface)
            assertEquals(ShortsPlatform.TikTok, detection.platform)
        }
        val browser = BrowserTarget("com.android.chrome", listOf("url_bar"))
        fun detect(url: String) =
            checkNotNull(
                BrowserUrlDetector.detect(
                    browser,
                    FakeScreenQuery(texts = mapOf("com.android.chrome:id/url_bar" to url)),
                    context
                )
            )
        val video = detect("https://www.tiktok.com/@someone/video/7312345678901234567")
        assertTrue(video.isShort)
        assertEquals(ShortsPlatform.TikTok, video.platform)
        assertTrue(detect("tiktok.com/").isShort)
        assertTrue(detect("m.tiktok.com/foryou").isShort)
        assertTrue(detect("www.douyin.com/").isShort)
        assertNull(detect("tiktok.com.evil.example/").platform)
        // Edge and Samsung Browser show only the host.
        assertTrue(detect("www.tiktok.com").isShort)
    }
}
