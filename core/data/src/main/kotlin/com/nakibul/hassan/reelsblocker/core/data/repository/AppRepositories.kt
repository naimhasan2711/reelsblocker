package com.nakibul.hassan.reelsblocker.core.data.repository

import com.nakibul.hassan.reelsblocker.core.common.dispatchers.Dispatcher
import com.nakibul.hassan.reelsblocker.core.common.dispatchers.ReelsDispatcher
import com.nakibul.hassan.reelsblocker.core.database.DailyStatsDao
import com.nakibul.hassan.reelsblocker.core.database.DailyStatsEntity
import com.nakibul.hassan.reelsblocker.core.datastore.PinLocalDataSource
import com.nakibul.hassan.reelsblocker.core.datastore.PreferencesLocalDataSource
import com.nakibul.hassan.reelsblocker.core.domain.repository.PinRepository
import com.nakibul.hassan.reelsblocker.core.domain.repository.PreferencesRepository
import com.nakibul.hassan.reelsblocker.core.domain.repository.StatsRepository
import com.nakibul.hassan.reelsblocker.core.model.AppPreferences
import com.nakibul.hassan.reelsblocker.core.model.DailyStats
import com.nakibul.hassan.reelsblocker.core.model.PinAttempts
import com.nakibul.hassan.reelsblocker.core.model.PlatformShare
import com.nakibul.hassan.reelsblocker.core.model.StatsDelta
import com.nakibul.hassan.reelsblocker.core.security.PinHash
import com.nakibul.hassan.reelsblocker.core.security.PinHasher
import java.time.Duration
import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

class DataStorePreferencesRepository
@Inject
constructor(private val local: PreferencesLocalDataSource) :
    PreferencesRepository {
    override val preferences: Flow<AppPreferences> = local.preferences

    override suspend fun update(transform: (AppPreferences) -> AppPreferences) = local.update(transform)
}

class RoomStatsRepository
@Inject
constructor(private val dao: DailyStatsDao) : StatsRepository {
    override fun observe(from: LocalDate): Flow<List<DailyStats>> =
        dao.observeFrom(from.toString()).map { rows -> rows.mapNotNull { it.toModelOrNull() } }

    override suspend fun add(
        date: LocalDate,
        delta: StatsDelta
    ) = dao.add(
        DailyStatsEntity(
            date = date.toString(),
            shortsWatched = delta.shortsWatched,
            watchTimeMillis = delta.watchTime.toMillis(),
            shortsBlocked = delta.shortsBlocked,
            locks = delta.locks,
            instagramWatched = delta.instagram.watched,
            instagramWatchTimeMillis = delta.instagram.watchTime.toMillis(),
            instagramBlocked = delta.instagram.blocked,
            facebookWatched = delta.facebook.watched,
            facebookWatchTimeMillis = delta.facebook.watchTime.toMillis(),
            facebookBlocked = delta.facebook.blocked,
            tiktokWatched = delta.tiktok.watched,
            tiktokWatchTimeMillis = delta.tiktok.watchTime.toMillis(),
            tiktokBlocked = delta.tiktok.blocked
        )
    )

    override suspend fun deleteBefore(date: LocalDate) = dao.deleteBefore(date.toString())

    override suspend fun oldestDate(): LocalDate? = dao.oldestDate()?.let(LocalDate::parse)

    /** A row with an unreadable date (only possible through tampering) is skipped, not fatal. */
    private fun DailyStatsEntity.toModelOrNull(): DailyStats? =
        runCatching { LocalDate.parse(date) }.getOrNull()?.let {
            DailyStats(
                date = it,
                shortsWatched = shortsWatched,
                watchTime = Duration.ofMillis(watchTimeMillis),
                shortsBlocked = shortsBlocked,
                locks = locks,
                instagram =
                    PlatformShare(instagramWatched, Duration.ofMillis(instagramWatchTimeMillis), instagramBlocked),
                facebook = PlatformShare(facebookWatched, Duration.ofMillis(facebookWatchTimeMillis), facebookBlocked),
                tiktok = PlatformShare(tiktokWatched, Duration.ofMillis(tiktokWatchTimeMillis), tiktokBlocked)
            )
        }
}

/** Hashing is CPU-heavy (PBKDF2), so it runs on the default dispatcher, never on main. */
class DataStorePinRepository
@Inject
constructor(
    private val local: PinLocalDataSource,
    private val hasher: PinHasher,
    @Dispatcher(ReelsDispatcher.Default) private val cpu: CoroutineDispatcher
) : PinRepository {
    override val isSet: Flow<Boolean> = local.isSet
    override val attempts: Flow<PinAttempts> = local.attempts

    override suspend fun store(pin: String) {
        val hashed = withContext(cpu) { hasher.hash(pin) }
        local.storeHash(hashed.hash, hashed.salt, hashed.iterations)
    }

    override suspend fun matches(pin: String): Boolean {
        val stored = local.pin.first()
        if (!stored.isSet) return false
        return withContext(cpu) { hasher.matches(pin, PinHash(stored.hash, stored.salt, stored.iterations)) }
    }

    override suspend fun updateAttempts(transform: (PinAttempts) -> PinAttempts) = local.updateAttempts(transform)

    override suspend fun clear() = local.clear()
}
