package com.nakibul.hassan.reelsblocker.core.model

import java.time.Duration

/** What the home screen shows about the blocker itself (F6, acceptance criterion 5). */
data class ProtectionHealth(
    /** The user enabled our accessibility service in system settings. */
    val serviceEnabled: Boolean = false,
    /** The system has bound the service and it is processing events. */
    val serviceRunning: Boolean = false,
    /** Escalation repeatedly failed: detection rules probably need an update (brief §3.3). */
    val detectionNeedsUpdate: Boolean = false,
    /** p95 of event evaluation time over the recent window; null until measured (brief §7). */
    val evaluationP95: Duration? = null,
    /**
     * Battery optimization applies to the app. Many OEMs then stop background services, including
     * accessibility services; Settings and onboarding offer the fix. Not an error on its own.
     */
    val batteryRestricted: Boolean = false
) {
    /** Blocking can work right now. */
    val isHealthy: Boolean get() = serviceEnabled && serviceRunning
}
