package com.nakibul.hassan.reelsblocker.core.data

import androidx.datastore.core.DataStoreFactory
import com.nakibul.hassan.reelsblocker.core.data.repository.AppVersionCode
import com.nakibul.hassan.reelsblocker.core.data.repository.BundledRuleSetSource
import com.nakibul.hassan.reelsblocker.core.data.repository.DataStorePolicyRepository
import com.nakibul.hassan.reelsblocker.core.data.repository.DataStoreUsageCounterRepository
import com.nakibul.hassan.reelsblocker.core.datastore.CounterLocalDataSource
import com.nakibul.hassan.reelsblocker.core.datastore.PolicyLocalDataSource
import com.nakibul.hassan.reelsblocker.core.datastore.ProtoSerializer
import com.nakibul.hassan.reelsblocker.core.datastore.StoredCounter
import com.nakibul.hassan.reelsblocker.core.datastore.StoredPolicy
import com.nakibul.hassan.reelsblocker.core.model.BlockMode
import com.nakibul.hassan.reelsblocker.core.model.UsageCounter
import java.io.File
import java.time.LocalDate
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeFalse
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** Real DataStore files: settings and counters survive "process death" (criteria 2, 11). */
@OptIn(ExperimentalCoroutinesApi::class)
class RepositoriesTest {
    @get:Rule
    val folder = TemporaryFolder()

    private fun policyRepository(
        file: File,
        scope: CoroutineScope
    ) = DataStorePolicyRepository(
        PolicyLocalDataSource(
            DataStoreFactory.create(ProtoSerializer(StoredPolicy.serializer(), StoredPolicy()), scope = scope) { file }
        )
    )

    private fun counterRepository(
        file: File,
        scope: CoroutineScope
    ) = CounterLocalDataSource(
        DataStoreFactory.create(ProtoSerializer(StoredCounter.serializer(), StoredCounter()), scope = scope) { file }
    )

    @Test
    fun policyPersistsAcrossInstances() =
        runTest {
            val file = File(folder.root, "settings.pb")
            val firstScope = CoroutineScope(UnconfinedTestDispatcher(testScheduler) + SupervisorJob())
            val first = policyRepository(file, firstScope)
            assertEquals(false, first.policy.first().enabled)
            first.update { it.copy(enabled = true, mode = BlockMode.ShortsLimit(limit = 4)) }
            firstScope.cancel()

            val secondScope = CoroutineScope(UnconfinedTestDispatcher(testScheduler) + SupervisorJob())
            val reopened = policyRepository(file, secondScope).policy.first()
            assertTrue(reopened.enabled)
            assertEquals(BlockMode.ShortsLimit(limit = 4), reopened.mode)
            secondScope.cancel()
        }

    @Test
    fun counterPersistsAndClears() =
        // DataStore replaces its file with File.renameTo, which fails over an existing file on Windows
        // hosts only; Android (and the Linux CI) are unaffected.
        runTest {
            assumeFalse(System.getProperty("os.name").startsWith("Windows"))
            val file = File(folder.root, "secure.pb")
            val scope = CoroutineScope(UnconfinedTestDispatcher(testScheduler) + SupervisorJob())
            val local = counterRepository(file, scope)
            val repository = DataStoreUsageCounterRepository(local)
            assertNull(repository.counter.first())
            val day = LocalDate.of(2026, 1, 5)
            repository.update { UsageCounter(period = day, shortsCount = (it?.shortsCount ?: 0) + 1) }
            repository.update { checkNotNull(it).copy(shortsCount = it.shortsCount + 1) }
            assertEquals(2, repository.counter.first()?.shortsCount)
            local.clear()
            assertNull(repository.counter.first())
            scope.cancel()
        }

    @Test
    fun bundledRulesAreAvailableImmediately() {
        val source = BundledRuleSetSource(AppVersionCode(1_000))
        assertTrue("com.google.android.youtube" in source.rules.value.packages)
    }
}
