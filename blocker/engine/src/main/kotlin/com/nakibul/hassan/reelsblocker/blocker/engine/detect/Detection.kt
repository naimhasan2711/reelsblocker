package com.nakibul.hassan.reelsblocker.blocker.engine.detect

import com.nakibul.hassan.reelsblocker.blocker.engine.rules.FingerprintStrength
import com.nakibul.hassan.reelsblocker.blocker.engine.rules.TargetRule
import com.nakibul.hassan.reelsblocker.blocker.engine.screen.ScreenQuery
import com.nakibul.hassan.reelsblocker.blocker.engine.url.SiteMatchers
import com.nakibul.hassan.reelsblocker.core.model.ShortsPlatform
import java.security.MessageDigest
import java.security.SecureRandom

/** Salted, in-memory identity of the Short on screen (brief §4.3). */
data class Fingerprint(val hash: Long, val strength: FingerprintStrength)

/**
 * Outcome of one evaluation. Contains no strings by design (privacy test enforces it).
 * [matchedSignals] is a bitmask of signal indices, used only by the debug Inspector.
 */
data class Detection(
    val isShort: Boolean,
    /** Any YouTube surface (the YouTube app, or a YouTube page in a browser), for "Lock all of YouTube". */
    val isYouTubeSurface: Boolean,
    val score: Double,
    val fingerprint: Fingerprint? = null,
    /** True when the rules define a fingerprint for this target, so a missing one is a health signal. */
    val fingerprintExpected: Boolean = false,
    val matchedSignals: Long = 0L,
    /** Which platform the screen belongs to (stats split, ADR-051); null when no known site is on screen. */
    val platform: ShortsPlatform? = null,
    /** The app's feed has no fingerprint: each swipe is the next Short (TikTok, ADR-059). */
    val eachSwipeIsAShort: Boolean = false
)

class DetectionContext(val sites: SiteMatchers, val fingerprinter: ShortFingerprinter)

/** Strategy for one kind of target (brief §3.2). New strategies plug in without touching the service. */
interface ShortsDetector {
    val id: String

    /** Returns null when the screen gives no information (e.g. the address bar isn't visible). */
    fun detect(
        target: TargetRule,
        query: ScreenQuery,
        context: DetectionContext
    ): Detection?
}

/**
 * Hashes Short identities with a random per-session salt so hashes can't be linked across sessions
 * or to real video IDs. [rotate] when the service stops (brief §4.3).
 */
class ShortFingerprinter(private val random: SecureRandom = SecureRandom()) {
    private var salt: ByteArray = newSalt()

    fun hash(value: String): Long {
        val digest = MessageDigest.getInstance("SHA-256")
        digest.update(salt)
        val bytes = digest.digest(value.toByteArray(Charsets.UTF_8))
        return bytes.take(Long.SIZE_BYTES).fold(0L) { acc, b -> (acc shl Byte.SIZE_BITS) or (b.toLong() and BYTE_MASK) }
    }

    fun rotate() {
        salt = newSalt()
    }

    private fun newSalt(): ByteArray = ByteArray(SALT_BYTES).also(random::nextBytes)

    private companion object {
        const val SALT_BYTES = 16
        const val BYTE_MASK = 0xFFL
    }
}
