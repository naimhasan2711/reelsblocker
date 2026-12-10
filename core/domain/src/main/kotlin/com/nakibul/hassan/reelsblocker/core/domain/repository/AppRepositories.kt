package com.nakibul.hassan.reelsblocker.core.domain.repository

import com.nakibul.hassan.reelsblocker.core.model.AppPreferences
import com.nakibul.hassan.reelsblocker.core.model.DailyStats
import com.nakibul.hassan.reelsblocker.core.model.PinAttempts
import com.nakibul.hassan.reelsblocker.core.model.RulesCheckResult
import com.nakibul.hassan.reelsblocker.core.model.RulesStatus
import com.nakibul.hassan.reelsblocker.core.model.StatsDelta
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow

interface PreferencesRepository {
    val preferences: Flow<AppPreferences>

    suspend fun update(transform: (AppPreferences) -> AppPreferences)
}

/** Per-period usage numbers (Room, `stats.db`). */
interface StatsRepository {
    /** Stored days on or after [from], oldest first. Days without activity are absent. */
    fun observe(from: LocalDate): Flow<List<DailyStats>>

    suspend fun add(
        date: LocalDate,
        delta: StatsDelta
    )

    suspend fun deleteBefore(date: LocalDate)

    /** The earliest day with stats, or null when there are none. */
    suspend fun oldestDate(): LocalDate?
}

/**
 * The PIN is stored only as a salted slow hash (`core:security`); this port never returns it.
 * Backed by `pin.pb`, which is excluded from backups.
 */
interface PinRepository {
    val isSet: Flow<Boolean>
    val attempts: Flow<PinAttempts>

    suspend fun store(pin: String)

    suspend fun matches(pin: String): Boolean

    suspend fun updateAttempts(transform: (PinAttempts) -> PinAttempts)

    suspend fun clear()
}

/** Signed remote detection-rule updates (ADR-049). Blocking never waits on the network. */
interface RulesUpdateRepository {
    val status: Flow<RulesStatus>

    /** Downloads, verifies and applies newer rules if there are any. Never throws. */
    suspend fun checkForUpdate(): RulesCheckResult
}
