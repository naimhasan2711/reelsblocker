package com.nakibul.hassan.reelsblocker.core.datastore

import androidx.datastore.core.DataStore
import com.nakibul.hassan.reelsblocker.core.model.BlockingPolicy
import com.nakibul.hassan.reelsblocker.core.model.UsageCounter
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** Settings file (`datastore/settings.pb`, backed up). */
@Singleton
class PolicyLocalDataSource
@Inject
constructor(private val store: DataStore<StoredPolicy>) {
    val policy: Flow<BlockingPolicy> = store.data.map { it.toModel() }

    /** Atomic read-modify-write; persisted before returning. */
    suspend fun update(transform: (BlockingPolicy) -> BlockingPolicy): BlockingPolicy =
        store.updateData { transform(it.toModel()).toStored() }.toModel()
}

/** Usage counter and lock state (`datastore/secure.pb`, never backed up; encrypted in Phase 4). */
@Singleton
class CounterLocalDataSource
@Inject
constructor(private val store: DataStore<StoredCounter>) {
    val counter: Flow<UsageCounter?> = store.data.map { it.toModel() }

    suspend fun update(transform: (UsageCounter?) -> UsageCounter): UsageCounter =
        checkNotNull(store.updateData { transform(it.toModel()).toStored() }.toModel())

    /** "Delete all my data" (brief §4.3) and tests. */
    suspend fun clear() {
        store.updateData { StoredCounter() }
    }
}
