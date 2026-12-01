package com.nakibul.hassan.reelsblocker.core.common.telemetry

/**
 * Telemetry ports (ADR-009). Every implementation must be opt-in and default OFF.
 * Only allowlisted, non-identifying values may be sent — never screen content, URLs or titles.
 */
interface CrashReporter {
    fun setCollectionEnabled(enabled: Boolean)

    fun recordNonFatal(throwable: Throwable)

    /** [key] must be one of [CrashKey]; values are short machine strings (e.g. a rules version). */
    fun setKey(
        key: CrashKey,
        value: String
    )
}

enum class CrashKey(val wireName: String) {
    RulesVersion("rules_version"),
    ServiceState("service_state"),
    TargetAppVersion("target_app_version")
}

/** Anonymous health signals used to detect YouTube layout changes (brief §9). */
interface HealthSignals {
    fun detectionEscalated(
        rulesVersion: Int,
        targetPackage: String
    )
}

object NoOpCrashReporter : CrashReporter {
    override fun setCollectionEnabled(enabled: Boolean) = Unit

    override fun recordNonFatal(throwable: Throwable) = Unit

    override fun setKey(
        key: CrashKey,
        value: String
    ) = Unit
}

object NoOpHealthSignals : HealthSignals {
    override fun detectionEscalated(
        rulesVersion: Int,
        targetPackage: String
    ) = Unit
}
