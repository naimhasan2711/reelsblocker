package com.nakibul.hassan.reelsblocker.core.database

import androidx.room.testing.MigrationTestHelper
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * Every schema step keeps existing stats (the exported schemas are the source of truth). A day
 * written by version 1 must survive to the latest version with its numbers intact and the new
 * per-app columns at zero.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [36])
class StatsMigrationTest {
    @get:Rule
    val helper = MigrationTestHelper(InstrumentationRegistry.getInstrumentation(), StatsDatabase::class.java)

    @Test
    fun `stats from version 1 survive every migration`() {
        val db = path(DB)
        helper.createDatabase(db, 1).use { v1 ->
            v1.execSQL(
                "INSERT INTO daily_stats (date, shortsWatched, watchTimeMillis, shortsBlocked, locks) " +
                    "VALUES ('2026-01-05', 7, 120000, 3, 1)"
            )
        }
        val latest = helper.runMigrationsAndValidate(db, LATEST, true)
        latest.query(
            "SELECT shortsWatched, watchTimeMillis, shortsBlocked, locks, instagramWatched, facebookBlocked, " +
                "tiktokWatchTimeMillis FROM daily_stats WHERE date = '2026-01-05'"
        ).use { row ->
            assertEquals(1, row.count)
            row.moveToFirst()
            assertEquals(listOf(7L, 120000L, 3L, 1L, 0L, 0L, 0L), (0 until row.columnCount).map(row::getLong))
        }
    }

    @Test
    fun `each single step validates against its exported schema`() {
        for (from in 1 until LATEST) {
            val name = path("step-$from.db")
            helper.createDatabase(name, from).close()
            helper.runMigrationsAndValidate(name, from + 1, true).close()
        }
    }

    /** The full path: on Windows the helper rejects a bare name (it compares it to the file path). */
    private fun path(name: String): String =
        ApplicationProvider.getApplicationContext<android.content.Context>().getDatabasePath(name).absolutePath

    private companion object {
        const val DB = "migration-test.db"
        const val LATEST = 4
    }
}
