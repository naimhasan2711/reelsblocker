package com.nakibul.hassan.reelsblocker.blocker.engine.detect

import com.nakibul.hassan.reelsblocker.blocker.engine.rules.BundledRules
import com.nakibul.hassan.reelsblocker.blocker.engine.rules.FingerprintStrength
import com.nakibul.hassan.reelsblocker.core.testing.fixtures.Fixture
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.EnumSource

/**
 * Every bundled rule against every real device fixture: true positives and true negatives
 * (brief §5.3, acceptance criterion 3: zero false positives).
 */
class FixtureDetectionTest {
    private val fingerprinter = ShortFingerprinter()
    private val engine = DetectionEngine(BundledRules.load(), fingerprinter)

    @ParameterizedTest
    @EnumSource(Fixture::class)
    fun `bundled rules classify every fixture correctly`(fixture: Fixture) {
        val screen = fixture.screen()
        assertEquals(fixture.packageName, screen.foregroundPackage)
        val detection = checkNotNull(engine.evaluate(fixture.packageName, screen)) { "no detection for $fixture" }
        assertEquals(fixture.expectShort, detection.isShort, "isShort for $fixture")
        assertEquals(fixture.expectYouTubeSurface, detection.isYouTubeSurface, "isYouTubeSurface for $fixture")
    }

    @Test
    fun `Shorts screens score at least the threshold, normal screens score zero`() {
        val threshold = 0.8
        listOf(Fixture.YouTubeShortsTab1, Fixture.YouTubeShortsTab3, Fixture.YouTubeShortsSharedLink).forEach {
            assertTrue(checkNotNull(engine.evaluate(it.packageName, it.screen())).score >= threshold, "$it")
        }
        listOf(Fixture.YouTubeWatch, Fixture.YouTubeHomeWithMiniplayer).forEach {
            assertEquals(0.0, checkNotNull(engine.evaluate(it.packageName, it.screen())).score, "$it")
        }
    }

    @Test
    fun `YouTube fingerprints come from the Short's duration and differ between Shorts`() {
        val first =
            checkNotNull(engine.evaluate(Fixture.YouTubeShortsTab1.packageName, Fixture.YouTubeShortsTab1.screen()))
        val third =
            checkNotNull(engine.evaluate(Fixture.YouTubeShortsTab3.packageName, Fixture.YouTubeShortsTab3.screen()))
        assertEquals(FingerprintStrength.WEAK, first.fingerprint?.strength)
        assertNotEquals(first.fingerprint, third.fingerprint)
        assertTrue(first.fingerprintExpected)
    }

    @Test
    fun `a Short without a time bar is still detected but has no fingerprint`() {
        val fixture = Fixture.YouTubeShortsTab2NoTimeBar
        val detection = checkNotNull(engine.evaluate(fixture.packageName, fixture.screen()))
        assertTrue(detection.isShort)
        assertNull(detection.fingerprint)
        assertTrue(detection.fingerprintExpected)
    }

    @Test
    fun `browser Shorts get a strong fingerprint from the video ID`() {
        val chrome = checkNotNull(engine.evaluate(Fixture.ChromeShorts.packageName, Fixture.ChromeShorts.screen()))
        val brave = checkNotNull(engine.evaluate(Fixture.BraveShorts.packageName, Fixture.BraveShorts.screen()))
        assertEquals(FingerprintStrength.STRONG, chrome.fingerprint?.strength)
        assertNotEquals(chrome.fingerprint, brave.fingerprint) // different Shorts were open
        assertNull(
            checkNotNull(engine.evaluate(Fixture.ChromeWatch.packageName, Fixture.ChromeWatch.screen())).fingerprint
        )
    }

    @Test
    fun `fingerprints are salted per session`() {
        val fixture = Fixture.ChromeShorts
        val before = engine.evaluate(fixture.packageName, fixture.screen())?.fingerprint
        assertEquals(before, engine.evaluate(fixture.packageName, fixture.screen())?.fingerprint)
        fingerprinter.rotate()
        assertNotEquals(before, engine.evaluate(fixture.packageName, fixture.screen())?.fingerprint)
    }

    @Test
    fun `non-target packages and disabled detectors produce no detection`() {
        assertNull(engine.evaluate("com.whatsapp", Fixture.YouTubeShortsTab1.screen()))
        val killed = DetectionEngine(BundledRules.load().copy(disabledDetectors = setOf("app-screen")), fingerprinter)
        assertNull(killed.evaluate(Fixture.YouTubeShortsTab1.packageName, Fixture.YouTubeShortsTab1.screen()))
        assertNotNull(killed.evaluate(Fixture.ChromeShorts.packageName, Fixture.ChromeShorts.screen()))
        val noDetectors = DetectionEngine(BundledRules.load(), fingerprinter, detectors = emptyList())
        assertNull(noDetectors.evaluate(Fixture.ChromeShorts.packageName, Fixture.ChromeShorts.screen()))
    }

    @Test
    fun `a browser window without a readable address bar gives no information`() {
        // The YouTube app fixture has no Chrome url_bar node.
        assertNull(engine.evaluate(Fixture.ChromeShorts.packageName, Fixture.YouTubeShortsTab1.screen()))
    }
}
