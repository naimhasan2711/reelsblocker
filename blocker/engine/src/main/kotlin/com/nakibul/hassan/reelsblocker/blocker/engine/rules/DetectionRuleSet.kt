package com.nakibul.hassan.reelsblocker.blocker.engine.rules

import com.nakibul.hassan.reelsblocker.core.model.ShortsPlatform
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * Versioned detection rules (brief §3.2, docs/DETECTION_RULES.md). Pure data: no executable code.
 * Bundled with the app and optionally refreshed remotely (signed, monotonic [version]).
 */
@Serializable
data class DetectionRuleSet(
    val version: Int,
    /** Oldest app versionCode that understands this schema. */
    val minAppVersion: Int,
    val youtube: SiteUrlRule,
    /** Instagram Reels URLs (ADR-051). Optional so older rule files stay readable. */
    val instagram: SiteUrlRule? = null,
    /** Facebook Reels URLs (ADR-058). Optional so older rule files stay readable. */
    val facebook: SiteUrlRule? = null,
    /** TikTok and Douyin: every page of the site (ADR-059). Optional so older rule files stay readable. */
    val tiktok: SiteUrlRule? = null,
    val targets: List<TargetRule>,
    /** Kill switch: detector ids to disable in the field (e.g. "app-screen", "browser-url"). */
    val disabledDetectors: Set<String> = emptySet(),
    /**
     * Last day (ISO date, UTC) these rules may be used. Required for remote rules, so a leaked or
     * stale signed file stops working by itself; the bundled rules ship with the app and have none
     * (ADR-068).
     */
    val expiresOn: String? = null
) {
    val packages: Set<String> get() = targets.filter { it.enabled }.mapTo(linkedSetOf()) { it.packageName }

    fun targetFor(packageName: String): TargetRule? = targets.firstOrNull {
        it.enabled && it.packageName == packageName
    }

    /** True when [fullViewId] is one of the target's Shorts feed containers (scroll events worth forwarding). */
    fun isFeedContainer(
        packageName: String,
        fullViewId: String?
    ): Boolean {
        val target = targetFor(packageName) as? AppTarget ?: return false
        return fullViewId != null && target.feedViewIds.any { fullViewId(packageName, it) == fullViewId }
    }

    /**
     * True when a scroll from a view of [className] is a swipe in an app whose views have no ids
     * (Facebook's Reels list, ADR-058). Such scrolls only say "a swipe happened": their indices are
     * not trusted as positions.
     */
    fun isSwipeClass(
        packageName: String,
        className: String?
    ): Boolean {
        val target = targetFor(packageName) as? AppTarget ?: return false
        return className != null && className in target.feedScrollClasses
    }
}

/**
 * What counts as a site (YouTube, Instagram) and as its Shorts/Reels URL, shared by every browser
 * target (ADR-011, ADR-051).
 */
@Serializable
data class SiteUrlRule(
    val hostSuffixes: List<String>,
    val shortsPathPrefixes: List<String>,
    /** Optional extra regexes, validated by [SafeRegex]; only consulted for YouTube hosts. */
    val shortsUrlPatterns: List<String> = emptyList(),
    /**
     * HTML element ids that exist only on YouTube's mobile Shorts page (device-verified in Edge,
     * 2026-12-02). Checked when a browser's address bar shows only the host (ADR-046).
     */
    val webShortsIds: List<String> = emptyList(),
    /**
     * Every page of the site is short video (TikTok, ADR-059): [shortsPathPrefixes] then only pick
     * out a video id to tell videos apart.
     */
    val wholeSite: Boolean = false
)

@Serializable
sealed interface TargetRule {
    val packageName: String
    val enabled: Boolean
    val detector: String
}

/** A native app whose Shorts or Reels screen is recognized from view IDs (YouTube, Instagram). */
@Serializable
@SerialName("APP")
data class AppTarget(
    @SerialName("package") override val packageName: String,
    val signals: List<Signal>,
    val threshold: Double,
    val fingerprint: FingerprintRule? = null,
    /** Scrolling feed containers whose settled scroll position identifies the current Short. */
    val feedViewIds: List<String> = emptyList(),
    /**
     * For apps without view ids (ADR-058): class names whose scroll events are swipes to the next
     * Short, e.g. Facebook's vertical `RecyclerView` (its tab `ViewPager` is not one).
     */
    val feedScrollClasses: List<String> = emptyList(),
    /** Each swipe of the feed is the next Short, for apps with no fingerprint (TikTok, ADR-059). */
    val eachSwipeIsAShort: Boolean = false,
    override val enabled: Boolean = true,
    override val detector: String = APP_SCREEN_DETECTOR_ID
) : TargetRule

/** A browser whose address bar shows the current URL. */
@Serializable
@SerialName("BROWSER")
data class BrowserTarget(
    @SerialName("package") override val packageName: String,
    val urlBarIds: List<String>,
    /** Jetpack Compose test tags of the address bar (Firefox 160+), read from text or description. */
    val urlBarTags: List<String> = emptyList(),
    override val enabled: Boolean = true,
    override val detector: String = BROWSER_URL_DETECTOR_ID
) : TargetRule

@Serializable
data class Signal(
    val kind: SignalKind,
    /**
     * View ID; short ids ("reel_recycler") are expanded to "<package>:id/reel_recycler". For
     * [SignalKind.DESCRIPTION], the exact accessibility description to look for instead.
     */
    val value: String,
    val weight: Double,
    /** For [SignalKind.CONTENT_DESC_CONTAINS]: the text to look for (case-insensitive). */
    val contains: String? = null
)

@Serializable
enum class SignalKind {
    /** The view ID is present on screen. */
    VIEW_ID,

    /** The node with view ID [Signal.value] (or a close descendant) has a description containing [Signal.contains]. */
    CONTENT_DESC_CONTAINS,

    /**
     * A visible node's accessibility description is exactly [Signal.value]. For apps that strip
     * their view ids, such as Facebook (ADR-058). Descriptions are in the phone's language.
     */
    DESCRIPTION,

    /**
     * Any screen of the app (TikTok, ADR-059): the whole app is short video. [Signal.value] must be
     * "*".
     */
    ANY_SCREEN
}

/**
 * Where to read an in-memory identity for the current Short (brief §5.5.3). Never persisted.
 * [strength] says whether equal fingerprints really mean "same Short" (de-dup across a session)
 * or only that the Short probably didn't change (change detection only).
 */
@Serializable
data class FingerprintRule(
    /** Where to read; empty when [descriptionContains] is used instead. */
    val viewId: String = "",
    val source: TextSource,
    val transform: FingerprintTransform = FingerprintTransform.NONE,
    /** For [FingerprintTransform.TRAILING_NUMBERS]: how many trailing numbers to keep. */
    val keepLastNumbers: Int = 0,
    val strength: FingerprintStrength = FingerprintStrength.WEAK,
    /**
     * For apps without view ids (ADR-058): read the first visible description containing this text,
     * e.g. Facebook's "View <author>'s reels".
     */
    val descriptionContains: String? = null
)

@Serializable
enum class TextSource { TEXT, CONTENT_DESC }

@Serializable
enum class FingerprintTransform {
    NONE,

    /** Keep only the last N numbers (e.g. a Short's total duration from "0:03 of 0:48"). */
    TRAILING_NUMBERS
}

@Serializable
enum class FingerprintStrength { STRONG, WEAK }

/** Instagram's Android apps that APP targets may name (ADR-051). */
val INSTAGRAM_APP_PACKAGES: Set<String> = setOf("com.instagram.android")

/** Facebook's Android app that APP targets may name (ADR-058). */
val FACEBOOK_APP_PACKAGES: Set<String> = setOf("com.facebook.katana")

/** TikTok, TikTok Lite and Douyin (Lite), the only apps an ANY_SCREEN signal may block (ADR-059). */
val TIKTOK_APP_PACKAGES: Set<String> =
    setOf(
        "com.zhiliaoapp.musically",
        "com.ss.android.ugc.trill",
        "com.zhiliaoapp.musically.go",
        "com.ss.android.ugc.aweme",
        "com.ss.android.ugc.aweme.lite"
    )

/** The platform an APP target belongs to: Instagram's or Facebook's own app, otherwise a YouTube client. */
fun appPlatform(packageName: String): ShortsPlatform =
    when (packageName) {
        in INSTAGRAM_APP_PACKAGES -> ShortsPlatform.Instagram
        in FACEBOOK_APP_PACKAGES -> ShortsPlatform.Facebook
        in TIKTOK_APP_PACKAGES -> ShortsPlatform.TikTok
        else -> ShortsPlatform.YouTube
    }

const val APP_SCREEN_DETECTOR_ID = "app-screen"
const val BROWSER_URL_DETECTOR_ID = "browser-url"
