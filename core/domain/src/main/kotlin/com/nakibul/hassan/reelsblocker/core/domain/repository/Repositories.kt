package com.nakibul.hassan.reelsblocker.core.domain.repository

import com.nakibul.hassan.reelsblocker.core.model.BlockingPolicy
import com.nakibul.hassan.reelsblocker.core.model.UsageCounter
import kotlinx.coroutines.flow.Flow

/**
 * Ports implemented in `core:data`. `update` must be atomic (read-modify-write in one transaction,
 * e.g. DataStore `updateData`) and persist before returning (brief §5.5.9).
 */
interface PolicyRepository {
    val policy: Flow<BlockingPolicy>

    suspend fun update(transform: (BlockingPolicy) -> BlockingPolicy): BlockingPolicy
}

interface UsageCounterRepository {
    /** Null until the first usage is recorded. */
    val counter: Flow<UsageCounter?>

    suspend fun update(transform: (UsageCounter?) -> UsageCounter): UsageCounter
}

/** Emits when the wall clock or time zone changed (`ACTION_TIME_CHANGED`, `ACTION_TIMEZONE_CHANGED`). */
interface TimeChangeSignal {
    val changes: Flow<Unit>
}
