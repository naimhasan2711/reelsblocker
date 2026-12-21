package com.nakibul.hassan.reelsblocker.core.model

/** App-level choices that are not part of the blocking policy. Backed up with the settings. */
data class AppPreferences(
    val onboardingCompleted: Boolean = false,
    /** Android 12+ wallpaper colors instead of the brand palette. */
    val dynamicColor: Boolean = false,
    /** Crossfades instead of motion; also forced on when the system animator scale is 0. */
    val reduceMotion: Boolean = false,
    /** Solid bars instead of frosted glass. */
    val reduceTransparency: Boolean = false,
    /** Post a notification when protection is on but the accessibility service stopped (F22). */
    val protectionAlerts: Boolean = true,
    /**
     * Quiet notification that keeps the blocker in the foreground (ADR-056). Null: on for phones whose
     * battery manager closes background apps, see [keepAliveOn].
     */
    val keepAliveNotification: Boolean? = null,
    /** The one-time "lock it in Recents" tip on Home was acknowledged (vivo and similar, ADR-056). */
    val recentsTipSeen: Boolean = false
)
