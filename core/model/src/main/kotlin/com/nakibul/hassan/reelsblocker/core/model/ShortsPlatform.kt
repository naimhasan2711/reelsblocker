package com.nakibul.hassan.reelsblocker.core.model

/** Where a short video was seen (ADR-051, ADR-058). Each app has its own mode and limit (ADR-053). */
enum class ShortsPlatform {
    /** YouTube Shorts: the YouTube app or youtube.com/shorts in a browser. */
    YouTube,

    /** Instagram Reels: the Instagram app's Reels viewer or instagram.com/reel(s) in a browser. */
    Instagram,

    /** Facebook Reels: the Facebook app's Reels viewer or facebook.com/reel(s) in a browser (ADR-058). */
    Facebook,

    /**
     * TikTok, TikTok Lite and Douyin: the whole app is short videos, so every screen of it counts
     * (ADR-059); tiktok.com in a browser.
     */
    TikTok
}
