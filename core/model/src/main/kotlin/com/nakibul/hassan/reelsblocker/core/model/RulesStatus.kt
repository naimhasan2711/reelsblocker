package com.nakibul.hassan.reelsblocker.core.model

/** Where the active detection rules came from (ADR-049). */
enum class RulesOrigin { BUNDLED, REMOTE }

/** The active detection rules, shown in Settings. */
data class RulesStatus(
    val version: Int,
    val origin: RulesOrigin,
    /** Last successful check against the rules server, epoch millis; null = never. */
    val lastCheckedAt: Long? = null
)

/** Outcome of one update check. Failures never change the active rules. */
enum class RulesCheckResult { UPDATED, UP_TO_DATE, FAILED }
