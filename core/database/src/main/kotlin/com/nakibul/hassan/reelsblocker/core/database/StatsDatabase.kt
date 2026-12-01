package com.nakibul.hassan.reelsblocker.core.database

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

/**
 * One row per counting period, keyed by its ISO date (`2026-01-05`), so rows sort by date as text.
 * Numbers only (THREAT_MODEL I1). Backed up (`stats.db` in the backup rules).
 */
@Entity(tableName = "daily_stats")
data class DailyStatsEntity(
    @PrimaryKey val date: String,
    val shortsWatched: Int = 0,
    val watchTimeMillis: Long = 0,
    val shortsBlocked: Int = 0,
    val locks: Int = 0
)

@Dao
interface DailyStatsDao {
    @Query("SELECT * FROM daily_stats WHERE date >= :from ORDER BY date")
    fun observeFrom(from: String): Flow<List<DailyStatsEntity>>

    @Query("SELECT * FROM daily_stats WHERE date = :date")
    suspend fun get(date: String): DailyStatsEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun put(entity: DailyStatsEntity)

    @Query("DELETE FROM daily_stats WHERE date < :date")
    suspend fun deleteBefore(date: String)

    /** Read-add-write in one transaction (SQLite UPSERT needs API 30; minSdk is 26). */
    @Transaction
    suspend fun add(delta: DailyStatsEntity) {
        val day = get(delta.date) ?: DailyStatsEntity(delta.date)
        put(
            day.copy(
                shortsWatched = day.shortsWatched + delta.shortsWatched,
                watchTimeMillis = day.watchTimeMillis + delta.watchTimeMillis,
                shortsBlocked = day.shortsBlocked + delta.shortsBlocked,
                locks = day.locks + delta.locks
            )
        )
    }
}

@Database(entities = [DailyStatsEntity::class], version = 1, exportSchema = true)
abstract class StatsDatabase : RoomDatabase() {
    abstract fun dailyStats(): DailyStatsDao

    companion object {
        /** Referenced by the backup rules in `app/src/main/res/xml`. */
        const val NAME = "stats.db"
    }
}
