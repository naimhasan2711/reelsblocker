package com.nakibul.hassan.reelsblocker.blocker.engine.rules

import com.nakibul.hassan.reelsblocker.core.common.result.Outcome
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class RuleSetLoaderTest {
    private val bundled = BundledRules.load()

    private fun problemsOf(ruleSet: DetectionRuleSet) = RuleSetValidator.problems(ruleSet)

    private val youtubeApp = bundled.targetFor("com.google.android.youtube") as AppTarget
    private val instagramApp = bundled.targetFor("com.instagram.android") as AppTarget
    private val chrome = bundled.targets.filterIsInstance<BrowserTarget>().first()

    @Test
    fun `bundled rules are valid and cover YouTube, Instagram, Facebook, TikTok and twenty-two browsers`() {
        assertEquals(6, bundled.version)
        assertEquals(4_000, bundled.minAppVersion)
        assertEquals(30, bundled.packages.size)
        assertEquals(true, bundled.tiktok?.wholeSite)
        assertEquals(listOf("instagram.com"), bundled.instagram?.hostSuffixes)
        assertEquals(listOf("facebook.com"), bundled.facebook?.hostSuffixes)
        assertTrue("com.google.android.youtube" in bundled.packages)
        assertEquals(youtubeApp, bundled.targetFor("com.google.android.youtube"))
        assertNull(bundled.targetFor("com.example.unknown"))
    }

    @Test
    fun `round trip through JSON keeps the rule set`() {
        val parsed = RuleSetLoader.parse(RuleSetLoader.encode(bundled), appVersionCode = 4_000)
        assertEquals(Outcome.Success(bundled), parsed)
    }

    @Test
    fun `malformed and oversized documents are rejected`() {
        assertEquals(Outcome.Failure(RuleSetError.Malformed), RuleSetLoader.parse("{not json", 1))
        assertEquals(Outcome.Failure(RuleSetError.Malformed), RuleSetLoader.parse("""{"version":1}""", 1))
        val huge = " ".repeat(RuleSetLoader.MAX_DOCUMENT_CHARS + 1)
        assertEquals(Outcome.Failure(RuleSetError.Malformed), RuleSetLoader.parse(huge, 1))
        val badEnum = BundledRules.text().replace("\"VIEW_ID\"", "\"SCREENSHOT\"")
        assertEquals(Outcome.Failure(RuleSetError.Malformed), RuleSetLoader.parse(badEnum, 1))
    }

    @Test
    fun `unknown fields are ignored for forward compatibility`() {
        val extended = BundledRules.text().replaceFirst("{", """{"futureField": true,""")
        assertTrue(RuleSetLoader.parse(extended, 4_000) is Outcome.Success)
    }

    @Test
    fun `rules needing a newer app are rejected`() {
        val text = RuleSetLoader.encode(bundled.copy(minAppVersion = 50))
        assertEquals(Outcome.Failure(RuleSetError.RequiresNewerApp(50)), RuleSetLoader.parse(text, appVersionCode = 49))
    }

    @Test
    fun `invalid rule sets report problems`() {
        val text = RuleSetLoader.encode(bundled.copy(version = 0))
        val result = RuleSetLoader.parse(text, 1) as Outcome.Failure
        assertTrue((result.error as RuleSetError.Invalid).problems.contains("version must be >= 1"))
    }

    @Test
    fun `rollback and replay are refused`() {
        val newer = bundled.copy(version = 7)
        assertEquals(Outcome.Success(newer), RuleSetLoader.accept(newer, bundled))
        assertEquals(Outcome.Failure(RuleSetError.NotNewer(7, 6)), RuleSetLoader.accept(bundled, newer))
        assertEquals(Outcome.Failure(RuleSetError.NotNewer(6, 6)), RuleSetLoader.accept(bundled, bundled))
        assertEquals(Outcome.Success(bundled), RuleSetLoader.accept(bundled, null))
    }

    @Test
    fun `remote rules may only name known packages and must carry a near expiry date`() {
        val today = java.time.LocalDate.of(2026, 12, 10)
        val fresh = bundled.copy(version = 7, expiresOn = "2027-06-30")
        assertEquals(Outcome.Success(fresh), RuleSetLoader.acceptRemote(fresh, bundled, bundled, today))

        val banking = BrowserTarget("com.example.bank", urlBarIds = listOf("url_bar"))
        val widened = fresh.copy(targets = fresh.targets + banking)
        assertEquals(
            Outcome.Failure(RuleSetError.UnknownPackages(setOf("com.example.bank"))),
            RuleSetLoader.acceptRemote(widened, bundled, bundled, today)
        )
        val expired = Outcome.Failure(RuleSetError.Expired)
        assertEquals(expired, RuleSetLoader.acceptRemote(fresh.copy(expiresOn = null), bundled, bundled, today))
        assertEquals(expired, RuleSetLoader.acceptRemote(fresh.copy(expiresOn = "2026-12-09"), bundled, bundled, today))
        assertEquals(expired, RuleSetLoader.acceptRemote(fresh.copy(expiresOn = "2030-01-01"), bundled, bundled, today))
    }

    @Test
    fun `remote rules can't widen what counts as YouTube`() {
        val evil = bundled.copy(youtube = bundled.youtube.copy(hostSuffixes = listOf("youtube.com", "mybank.com")))
        assertTrue(problemsOf(evil).any { "mybank.com" in it })
        val empty = bundled.copy(youtube = SiteUrlRule(emptyList(), emptyList()))
        assertEquals(2, problemsOf(empty).size)
        val badPrefix = bundled.copy(youtube = bundled.youtube.copy(shortsPathPrefixes = listOf("shorts")))
        assertTrue(problemsOf(badPrefix).single().contains("must start with '/'"))
        val unsafe = bundled.copy(youtube = bundled.youtube.copy(shortsUrlPatterns = listOf("(a+)+$")))
        assertTrue(problemsOf(unsafe).single().contains("unsafe url pattern"))
    }

    @Test
    fun `remote rules can't widen what counts as Instagram`() {
        val instagram = checkNotNull(bundled.instagram)
        val evil = bundled.copy(instagram = instagram.copy(hostSuffixes = listOf("instagram.com", "mybank.com")))
        assertEquals(listOf("host 'mybank.com' is not an allowed instagram host"), problemsOf(evil))
        val noPaths = bundled.copy(instagram = instagram.copy(shortsPathPrefixes = emptyList()))
        assertEquals(listOf("instagram.shortsPathPrefixes is empty"), problemsOf(noPaths))
        // Rule files without Instagram stay valid.
        assertEquals(emptyList<String>(), problemsOf(bundled.copy(instagram = null)))
    }

    @Test
    fun `APP targets must be YouTube, Instagram, Facebook or TikTok clients`() {
        val bank = youtubeApp.copy(packageName = "com.example.bank")
        assertTrue(
            problemsOf(bundled.copy(targets = listOf(bank))).any {
                "must be YouTube, Instagram, Facebook or TikTok clients" in it
            }
        )
        val lookAlike = instagramApp.copy(packageName = "com.instagram.android.fake")
        assertTrue(problemsOf(bundled.copy(targets = listOf(lookAlike))).isNotEmpty())
        assertEquals(emptyList<String>(), problemsOf(bundled.copy(targets = listOf(instagramApp))))
        val facebookApp = checkNotNull(bundled.targetFor("com.facebook.katana"))
        assertEquals(emptyList<String>(), problemsOf(bundled.copy(targets = listOf(facebookApp))))
        assertTrue(
            problemsOf(bundled.copy(targets = listOf(youtubeApp.copy(packageName = "com.facebook.orca")))).isNotEmpty()
        )
        // Closing a whole app is only allowed for TikTok, never for another app.
        val tiktok = bundled.targetFor("com.zhiliaoapp.musically") as AppTarget
        assertEquals(emptyList<String>(), problemsOf(bundled.copy(targets = listOf(tiktok))))
        val wholeYouTube = tiktok.copy(packageName = "com.google.android.youtube")
        assertTrue(problemsOf(bundled.copy(targets = listOf(wholeYouTube))).any { "ANY_SCREEN" in it })
        val wholeInstagramSite = bundled.copy(instagram = bundled.instagram?.copy(wholeSite = true))
        assertTrue(problemsOf(wholeInstagramSite).any { "wholeSite" in it })
        val revanced = youtubeApp.copy(packageName = "app.revanced.android.youtube")
        assertEquals(emptyList<String>(), problemsOf(bundled.copy(targets = listOf(revanced))))
    }

    @Test
    fun `signal and threshold limits are enforced`() {
        val noSignals = youtubeApp.copy(signals = emptyList())
        assertTrue(problemsOf(bundled.copy(targets = listOf(noSignals))).any { "no signals" in it })
        val heavy = youtubeApp.copy(signals = listOf(Signal(SignalKind.VIEW_ID, "a", 1.5)), threshold = 1.0)
        assertTrue(problemsOf(bundled.copy(targets = listOf(heavy))).any { "weight" in it })
        val unreachable = youtubeApp.copy(threshold = 99.0)
        assertTrue(problemsOf(bundled.copy(targets = listOf(unreachable))).any { "threshold" in it })
        val many = youtubeApp.copy(signals = List(17) { Signal(SignalKind.VIEW_ID, "id$it", 0.1) }, threshold = 0.5)
        assertTrue(problemsOf(bundled.copy(targets = listOf(many))).any { "too many signals" in it })
        val badContains = youtubeApp.copy(
            signals =
                youtubeApp.signals + Signal(SignalKind.CONTENT_DESC_CONTAINS, "x", 0.2)
        )
        assertTrue(problemsOf(bundled.copy(targets = listOf(badContains))).any { "contains" in it })
        val okContains = youtubeApp.copy(
            signals =
                youtubeApp.signals + Signal(SignalKind.CONTENT_DESC_CONTAINS, "x", 0.2, "Shorts")
        )
        assertEquals(emptyList<String>(), problemsOf(bundled.copy(targets = listOf(okContains))))
    }

    @Test
    fun `view ids must be well-formed and belong to the target package`() {
        val foreign = youtubeApp.copy(
            signals = listOf(Signal(SignalKind.VIEW_ID, "com.other:id/x", 1.0)),
            threshold = 1.0
        )
        assertTrue(problemsOf(bundled.copy(targets = listOf(foreign))).any { "invalid view id" in it })
        val own = youtubeApp.copy(
            signals = listOf(Signal(SignalKind.VIEW_ID, "com.google.android.youtube:id/x", 1.0)),
            threshold = 1.0
        )
        assertEquals(emptyList<String>(), problemsOf(bundled.copy(targets = listOf(own))))
        val badFeed = youtubeApp.copy(feedViewIds = listOf("bad id"))
        assertTrue(problemsOf(bundled.copy(targets = listOf(badFeed))).any { "feed id" in it })
        val badUrlBar = chrome.copy(urlBarIds = listOf("1nope"))
        assertTrue(problemsOf(bundled.copy(targets = listOf(badUrlBar))).any { "url bar id" in it })
        val noUrlBar = chrome.copy(urlBarIds = emptyList())
        assertTrue(problemsOf(bundled.copy(targets = listOf(noUrlBar))).any { "no urlBarIds" in it })
    }

    @Test
    fun `fingerprint rules are validated`() {
        val fp = checkNotNull(youtubeApp.fingerprint)
        val badCount = youtubeApp.copy(fingerprint = fp.copy(keepLastNumbers = 9))
        assertTrue(problemsOf(bundled.copy(targets = listOf(badCount))).any { "keepLastNumbers" in it })
        val badId = youtubeApp.copy(fingerprint = fp.copy(viewId = "no spaces"))
        assertTrue(problemsOf(bundled.copy(targets = listOf(badId))).any { "fingerprint view id" in it })
    }

    @Test
    fun `targets must be unique, known and few`() {
        assertTrue(problemsOf(bundled.copy(targets = listOf(chrome, chrome))).any { "duplicate" in it })
        assertTrue(problemsOf(bundled.copy(targets = emptyList())).contains("no targets"))
        val many = List(65) { chrome.copy(packageName = "com.browser.b$it") }
        assertTrue(problemsOf(bundled.copy(targets = many)).contains("too many targets"))
        assertTrue(
            problemsOf(bundled.copy(targets = listOf(chrome.copy(detector = "x")))).any {
                "unknown detector" in
                    it
            }
        )
        assertTrue(
            problemsOf(bundled.copy(targets = listOf(youtubeApp.copy(detector = "x")))).any {
                "unknown detector" in
                    it
            }
        )
        assertTrue(
            problemsOf(bundled.copy(targets = listOf(chrome.copy(packageName = "nodots")))).any {
                "invalid package" in
                    it
            }
        )
        assertTrue(problemsOf(bundled.copy(minAppVersion = 0)).contains("minAppVersion must be >= 1"))
    }

    @Test
    fun `disabled targets drop out of the package list`() {
        val ruleSet = bundled.copy(targets = listOf(youtubeApp, chrome.copy(enabled = false)))
        assertEquals(setOf("com.google.android.youtube"), ruleSet.packages)
        assertNull(ruleSet.targetFor(chrome.packageName))
    }

    @Test
    fun `short view ids expand to full resource names`() {
        assertEquals("com.android.chrome:id/url_bar", fullViewId("com.android.chrome", "url_bar"))
        assertEquals("com.android.chrome:id/url_bar", fullViewId("com.android.chrome", "com.android.chrome:id/url_bar"))
    }

    @Test
    fun `web ids and url bar tags are validated`() {
        assertTrue(bundled.youtube.webShortsIds.contains("shorts-video"))
        assertTrue(bundled.targets.filterIsInstance<BrowserTarget>().any { "ADDRESSBAR_URL_BOX" in it.urlBarTags })
        val badWeb = bundled.copy(youtube = bundled.youtube.copy(webShortsIds = listOf("shorts video", "<script>")))
        assertTrue(problemsOf(badWeb).any { it.startsWith("invalid web id") })
        val tooMany = bundled.copy(youtube = bundled.youtube.copy(webShortsIds = List(17) { "id$it" }))
        assertTrue("too many webShortsIds" in problemsOf(tooMany))
        val badTag = bundled.copy(
            targets = bundled.targets.map {
                if (it ==
                    chrome
                ) {
                    chrome.copy(urlBarTags = listOf("bad tag"))
                } else {
                    it
                }
            }
        )
        assertTrue(problemsOf(badTag).any { it.contains("invalid url bar tag") })
    }
}
