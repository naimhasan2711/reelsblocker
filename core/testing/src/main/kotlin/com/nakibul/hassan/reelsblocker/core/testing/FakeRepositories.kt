package com.nakibul.hassan.reelsblocker.core.testing

import com.nakibul.hassan.reelsblocker.core.domain.repository.PolicyRepository
import com.nakibul.hassan.reelsblocker.core.domain.repository.TimeChangeSignal
import com.nakibul.hassan.reelsblocker.core.domain.repository.UsageCounterRepository
import com.nakibul.hassan.reelsblocker.core.model.BlockingPolicy
import com.nakibul.hassan.reelsblocker.core.model.UsageCounter
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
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
