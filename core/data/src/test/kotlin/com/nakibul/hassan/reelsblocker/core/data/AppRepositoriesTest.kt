package com.nakibul.hassan.reelsblocker.core.data

import androidx.datastore.core.DataStore
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nakibul.hassan.reelsblocker.core.data.repository.DataStorePinRepository
import com.nakibul.hassan.reelsblocker.core.data.repository.DataStorePreferencesRepository
import com.nakibul.hassan.reelsblocker.core.data.repository.RoomStatsRepository
import com.nakibul.hassan.reelsblocker.core.database.DailyStatsEntity
import com.nakibul.hassan.reelsblocker.core.database.StatsDatabase
import com.nakibul.hassan.reelsblocker.core.datastore.PinLocalDataSource
import com.nakibul.hassan.reelsblocker.core.datastore.PreferencesLocalDataSource
import com.nakibul.hassan.reelsblocker.core.datastore.StoredPin
import com.nakibul.hassan.reelsblocker.core.datastore.StoredPreferences
import com.nakibul.hassan.reelsblocker.core.model.AppPreferences
import com.nakibul.hassan.reelsblocker.core.model.DailyStats
import com.nakibul.hassan.reelsblocker.core.model.PinAttempts
import com.nakibul.hassan.reelsblocker.core.model.StatsDelta
import com.nakibul.hassan.reelsblocker.core.model.TrustedDeadline
import com.nakibul.hassan.reelsblocker.core.security.PinHasher
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** DataStore semantics (atomic update, flow of latest) without files, so it also runs on Windows. */
private class InMemoryDataStore<T>(initial: T) : DataStore<T> {
    private val state = MutableStateFlow(initial)
    private val mutex = Mutex()
    override val data = state

    override suspend fun updateData(transform: suspend (t: T) -> T): T = mutex.withLock {
        transform(state.value).also {
            state.value =
                it
        }
    }
}

@RunWith(AndroidJUnit4::class)
@Config(sdk = [36])
class AppRepositoriesTest {
    private val database =
        Room
            .inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), StatsDatabase::class.java)
            .allowMainThreadQueries()
            .build()

    @After
    fun close() = database.close()

    @Test
    fun statsAddUpPerDayAndPrune() =
        runTest {
            val stats = RoomStatsRepository(database.dailyStats())
            val day = LocalDate.of(2026, 1, 5)
            stats.add(day.minusDays(100), StatsDelta(shortsWatched = 9))
            stats.add(day, StatsDelta(shortsWatched = 1, watchTime = Duration.ofSeconds(20)))
            stats.add(day, StatsDelta(shortsWatched = 2, shortsBlocked = 3, locks = 1))
            database.dailyStats().put(DailyStatsEntity(date = "not-a-date", shortsWatched = 1))
            assertEquals(
                listOf(DailyStats(day, 3, Duration.ofSeconds(20), 3, 1)),
                stats.observe(day.minusDays(1)).first()
            )
            stats.deleteBefore(day.minusDays(90))
            assertEquals(1, stats.observe(day.minusDays(200)).first().size)
        }

    @Test
    fun preferencesRoundTripWithAlertsDefaultingOn() =
        runTest {
            val prefs =
                DataStorePreferencesRepository(PreferencesLocalDataSource(InMemoryDataStore(StoredPreferences())))
            assertEquals(AppPreferences(), prefs.preferences.first())
            val changed =
                AppPreferences(
                    onboardingCompleted = true,
                    dynamicColor = true,
                    reduceMotion = true,
                    reduceTransparency = true,
                    protectionAlerts = false
                )
            prefs.update { changed }
            assertEquals(changed, prefs.preferences.first())
        }

    @Test
    fun pinIsStoredAsHashAndAttemptsPersist() =
        runTest {
            val store = InMemoryDataStore(StoredPin())
            val pins =
                DataStorePinRepository(PinLocalDataSource(store), PinHasher(), StandardTestDispatcher(testScheduler))
            assertFalse(pins.isSet.first())
            assertFalse(pins.matches("2468"))
            pins.store("2468")
            assertTrue(pins.isSet.first())
            assertTrue(pins.matches("2468"))
            assertFalse(pins.matches("8642"))
            // Never stored in plain text.
            assertFalse(store.data.value.hash.contentEquals("2468".toByteArray()))
            val deadline =
                TrustedDeadline(Instant.EPOCH, 1, Duration.ofMinutes(1), Instant.EPOCH, Duration.ofSeconds(30))
            pins.updateAttempts { PinAttempts(failed = 5, lockedUntil = deadline) }
            assertEquals(PinAttempts(5, deadline), pins.attempts.first())
            pins.clear()
            assertFalse(pins.isSet.first())
            assertEquals(PinAttempts(), pins.attempts.first())
        }
}
