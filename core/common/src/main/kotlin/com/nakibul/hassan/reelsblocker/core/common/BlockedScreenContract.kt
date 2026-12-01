package com.nakibul.hassan.reelsblocker.core.common

/**
 * Cross-module component names. `:blocker:service` references the app's settings activity by
 * class name so it never depends on `:app` (ADR-019).
 */
object BlockedScreenContract {
    /** Settings entry point shown by the system next to our accessibility service. */
    const val MAIN_ACTIVITY_CLASS_NAME = "com.nakibul.hassan.reelsblocker.MainActivity"
}
