package com.nakibul.hassan.reelsblocker.core.testing.fixtures

/**
 * Catalog of real, scrubbed `uiautomator dump` fixtures (docs/DETECTION_RULES.md §3).
 * Captured 2026-12-01 on a Vivo V2405A, Android 17, YouTube 21.47.483 (English UI).
 */
enum class Fixture(
    val fileName: String,
    val packageName: String,
    val appVersion: String,
    val expectShort: Boolean,
    val expectYouTubeSurface: Boolean
) {
    YouTubeWatch("youtube-21.47.483_watch", YOUTUBE, YOUTUBE_VERSION, expectShort = false, expectYouTubeSurface = true),
    YouTubeHomeWithMiniplayer(
        "youtube-21.47.483_home-with-miniplayer",
        YOUTUBE,
        YOUTUBE_VERSION,
        expectShort = false,
        expectYouTubeSurface = true
    ),
    YouTubeShortsTab1(
        "youtube-21.47.483_shorts-tab-1",
        YOUTUBE,
        YOUTUBE_VERSION,
        expectShort = true,
        expectYouTubeSurface = true
    ),
    YouTubeShortsTab2NoTimeBar(
        "youtube-21.47.483_shorts-tab-2-no-timebar",
        YOUTUBE,
        YOUTUBE_VERSION,
        expectShort = true,
        expectYouTubeSurface = true
    ),
    YouTubeShortsTab3(
        "youtube-21.47.483_shorts-tab-3",
        YOUTUBE,
        YOUTUBE_VERSION,
        expectShort = true,
        expectYouTubeSurface = true
    ),
    YouTubeShortsSharedLink(
        "youtube-21.47.483_shorts-shared-link",
        YOUTUBE,
        YOUTUBE_VERSION,
        expectShort = true,
        expectYouTubeSurface = true
    ),

    /**
     * A video page and a channel page (with the mini player over it), captured 2026-12-21 on the same
     * vivo with YouTube 21.50.522. The channel's public name is replaced by "Fixture Channel" and
     * every other label is scrubbed to its shape (blocked channels, ADR-073).
     */
    YouTubeWatchChannel(
        "youtube-21.50.522_watch-channel",
        YOUTUBE,
        "21.50.522",
        expectShort = false,
        expectYouTubeSurface = true
    ),
    YouTubeChannelPage(
        "youtube-21.50.522_channel-page",
        YOUTUBE,
        "21.50.522",
        expectShort = false,
        expectYouTubeSurface = true
    ),
    ChromeShorts("chrome_shorts", CHROME, "unknown", expectShort = true, expectYouTubeSurface = true),
    ChromeWatch("chrome_watch", CHROME, "unknown", expectShort = false, expectYouTubeSurface = true),
    ChromeYouTubeHome("chrome_youtube-home", CHROME, "unknown", expectShort = false, expectYouTubeSurface = true),
    BraveShorts("brave_shorts", BRAVE, "unknown", expectShort = true, expectYouTubeSurface = true),
    BraveWatch("brave_watch", BRAVE, "unknown", expectShort = false, expectYouTubeSurface = true),

    /** Facebook's Reels tab, captured 2026-12-08 on the same vivo (ADR-058). */
    FacebookReelsTab(
        "facebook-588_reels-tab",
        FACEBOOK,
        "588.0.0.42.55",
        expectShort = true,
        expectYouTubeSurface = false
    )
    ;

    fun screen(): UiAutomatorScreen = UiAutomatorScreen.fromResource("/fixtures/$fileName.xml")
}

private const val YOUTUBE = "com.google.android.youtube"
private const val YOUTUBE_VERSION = "21.47.483"
private const val CHROME = "com.android.chrome"
private const val BRAVE = "com.brave.browser"
private const val FACEBOOK = "com.facebook.katana"
