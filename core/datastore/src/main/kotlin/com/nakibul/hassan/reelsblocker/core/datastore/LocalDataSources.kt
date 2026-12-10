package com.nakibul.hassan.reelsblocker.core.datastore

import androidx.datastore.core.DataStore
import com.nakibul.hassan.reelsblocker.core.model.AppPreferences
import com.nakibul.hassan.reelsblocker.core.model.BlockingPolicy
import com.nakibul.hassan.reelsblocker.core.model.PinAttempts
import com.nakibul.hassan.reelsblocker.core.model.UsageCounter
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** Settings file (`datastore/settings.pb`). Not backed up: it holds the lock state (ADR-062). */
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

/** App preferences (`datastore/prefs.pb`, backed up). */
@Singleton
class PreferencesLocalDataSource
@Inject
constructor(private val store: DataStore<StoredPreferences>) {
    val preferences: Flow<AppPreferences> = store.data.map { it.toModel() }

    suspend fun update(transform: (AppPreferences) -> AppPreferences) {
        store.updateData { transform(it.toModel()).toStored() }
    }
}

/**
 * PIN hash and attempts (`datastore/pin.pb`, never backed up). Hashing happens in `core:data` with
 * `core:security`; this class only stores bytes.
 */
@Singleton
class PinLocalDataSource
@Inject
constructor(private val store: DataStore<StoredPin>) {
    val pin: Flow<StoredPin> = store.data
    val isSet: Flow<Boolean> = store.data.map { it.isSet }
    val attempts: Flow<PinAttempts> = store.data.map { it.attempts() }

    suspend fun storeHash(
        hash: ByteArray,
        salt: ByteArray,
        iterations: Int
    ) {
        store.updateData { it.copy(hash = hash, salt = salt, iterations = iterations) }
    }

    suspend fun updateAttempts(transform: (PinAttempts) -> PinAttempts) {
        store.updateData { stored ->
            val next = transform(stored.attempts())
            stored.copy(failedAttempts = next.failed, lockedUntil = next.lockedUntil?.toStored())
        }
    }

    suspend fun clear() {
        store.updateData { StoredPin() }
    }
}
