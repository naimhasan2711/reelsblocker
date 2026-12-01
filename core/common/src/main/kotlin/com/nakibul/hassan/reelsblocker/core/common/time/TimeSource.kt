package com.nakibul.hassan.reelsblocker.core.common.time

import java.time.Duration
import java.time.Instant
import java.time.ZoneId

/**
 * Abstraction over every clock the app reads. Pure Kotlin so domain logic is testable with a fake.
 *
 * - [now] is wall-clock time and can be changed by the user.
 * - [elapsedRealtime] is monotonic since boot (Android `SystemClock.elapsedRealtime`) and can't be
 *   changed by the user; it resets on reboot.
 * - [bootCount] identifies the current boot so elapsed anchors from a previous boot are discarded.
 *
 * Tamper-resistant lock arithmetic built on top of this lives in `TrustedClock` (ADR-012).
 */
interface TimeSource {
    fun now(): Instant

    fun elapsedRealtime(): Duration

    fun zone(): ZoneId

    fun bootCount(): Int

    /**
     * True when the device takes its wall clock from the network (`Settings.Global.AUTO_TIME`).
     * Wall-clock progress across a reboot is only fully trusted in that case (ADR-012a).
     */
    fun autoTimeEnabled(): Boolean
}
