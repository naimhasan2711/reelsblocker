package com.nakibul.hassan.reelsblocker.core.testing

import com.nakibul.hassan.reelsblocker.core.domain.repository.PinRepository
import com.nakibul.hassan.reelsblocker.core.domain.repository.PolicyRepository
import com.nakibul.hassan.reelsblocker.core.domain.repository.PreferencesRepository
import com.nakibul.hassan.reelsblocker.core.domain.repository.RulesUpdateRepository
import com.nakibul.hassan.reelsblocker.core.domain.repository.StatsRepository
import com.nakibul.hassan.reelsblocker.core.domain.repository.TimeChangeSignal
import com.nakibul.hassan.reelsblocker.core.domain.repository.UsageCounterRepository
import com.nakibul.hassan.reelsblocker.core.model.AppPreferences
import com.nakibul.hassan.reelsblocker.core.model.BlockingPolicy
import com.nakibul.hassan.reelsblocker.core.model.DailyStats
import com.nakibul.hassan.reelsblocker.core.model.PinAttempts
import com.nakibul.hassan.reelsblocker.core.model.RulesCheckResult
import com.nakibul.hassan.reelsblocker.core.model.RulesOrigin
import com.nakibul.hassan.reelsblocker.core.model.RulesStatus
import com.nakibul.hassan.reelsblocker.core.model.StatsDelta
import com.nakibul.hassan.reelsblocker.core.model.UsageCounter
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.updateAndGet

class FakePolicyRepository(initial: BlockingPolicy = BlockingPolicy()) : PolicyRepository {
    private val state = MutableStateFlow(initial)
    override val policy: StateFlow<BlockingPolicy> = state

    override suspend fun update(transform: (BlockingPolicy) -> BlockingPolicy): BlockingPolicy = state.updateAndGet(
        transform
    )
}

class FakeUsageCounterRepository(initial: UsageCounter? = null) : UsageCounterRepository {
    private val state = MutableStateFlow(initial)
    override val counter: StateFlow<UsageCounter?> = state

    override suspend fun update(transform: (UsageCounter?) -> UsageCounter): UsageCounter {
        val updated = transform(state.value)
        state.value = updated
        return updated
    }
}

class FakeTimeChangeSignal : TimeChangeSignal {
    private val flow = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    override val changes = flow.asSharedFlow()

    fun emitChange() {
        flow.tryEmit(Unit)
    }
}

class FakePreferencesRepository(initial: AppPreferences = AppPreferences()) : PreferencesRepository {
    private val state = MutableStateFlow(initial)
    override val preferences: StateFlow<AppPreferences> = state

    override suspend fun update(transform: (AppPreferences) -> AppPreferences) {
        state.update(transform)
    }
}

/** In-memory stats keyed by date; mirrors the Room implementation's "add to the day" semantics. */
class FakeStatsRepository : StatsRepository {
    private val state = MutableStateFlow<Map<LocalDate, DailyStats>>(emptyMap())
    val days: Map<LocalDate, DailyStats> get() = state.value
    var deletedBefore: LocalDate? = null
        private set

    override fun observe(from: LocalDate): Flow<List<DailyStats>> =
        state.map { all -> all.values.filter { !it.date.isBefore(from) }.sortedBy { it.date } }

    override suspend fun add(
        date: LocalDate,
        delta: StatsDelta
    ) {
        state.update { all ->
            val day = all[date] ?: DailyStats(date)
            all + (
                date to
                    day.copy(
                        shortsWatched = day.shortsWatched + delta.shortsWatched,
                        watchTime = day.watchTime + delta.watchTime,
                        shortsBlocked = day.shortsBlocked + delta.shortsBlocked,
                        locks = day.locks + delta.locks,
                        instagram = day.instagram + delta.instagram,
                        facebook = day.facebook + delta.facebook,
                        tiktok = day.tiktok + delta.tiktok
                    )
                )
        }
    }

    override suspend fun oldestDate(): LocalDate? = state.value.keys.minOrNull()

    override suspend fun deleteBefore(date: LocalDate) {
        deletedBefore = date
        state.update { all -> all.filterKeys { !it.isBefore(date) } }
    }

    fun put(vararg stats: DailyStats) {
        state.update { all -> all + stats.associateBy { it.date } }
    }
}

/** Plain-text PIN store for tests only; the real one keeps a PBKDF2 hash. */
class FakePinRepository(pin: String? = null) : PinRepository {
    private val pinState = MutableStateFlow(pin)
    private val attemptState = MutableStateFlow(PinAttempts())
    override val isSet: Flow<Boolean> = pinState.map { it != null }
    override val attempts: StateFlow<PinAttempts> = attemptState

    override suspend fun store(pin: String) {
        pinState.value = pin
    }

    override suspend fun matches(pin: String): Boolean = pinState.value == pin

    override suspend fun updateAttempts(transform: (PinAttempts) -> PinAttempts) {
        attemptState.update(transform)
    }

    override suspend fun clear() {
        pinState.value = null
        attemptState.value = PinAttempts()
    }
}

class FakeRulesUpdateRepository(
    initial: RulesStatus = RulesStatus(version = 1, origin = RulesOrigin.BUNDLED),
    var nextResult: RulesCheckResult = RulesCheckResult.UP_TO_DATE,
    private val updatedVersion: Int = 2
) : RulesUpdateRepository {
    private val state = MutableStateFlow(initial)
    var checks = 0
        private set

    override val status: Flow<RulesStatus> = state

    override suspend fun checkForUpdate(): RulesCheckResult {
        checks++
        if (nextResult == RulesCheckResult.UPDATED) {
            state.value = RulesStatus(updatedVersion, RulesOrigin.REMOTE, lastCheckedAt = 0L)
        }
        return nextResult
    }
}
