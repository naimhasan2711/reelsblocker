package com.nakibul.hassan.reelsblocker.core.testing

import com.nakibul.hassan.reelsblocker.core.domain.repository.ProtectionHealthRepository
import com.nakibul.hassan.reelsblocker.core.model.ProtectionHealth
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.test.TestDispatcher
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.rules.TestWatcher
import org.junit.runner.Description

/** JUnit 4 rule for ViewModel tests in Android modules (ADR-005): swaps `Dispatchers.Main`. */
@OptIn(ExperimentalCoroutinesApi::class)
class MainDispatcherRule(val dispatcher: TestDispatcher = UnconfinedTestDispatcher()) : TestWatcher() {
    override fun starting(description: Description) = Dispatchers.setMain(dispatcher)

    override fun finished(description: Description) = Dispatchers.resetMain()
}

class FakeProtectionHealthRepository(initial: ProtectionHealth = ProtectionHealth()) : ProtectionHealthRepository {
    val state = MutableStateFlow(initial)
    override val health: StateFlow<ProtectionHealth> = state
    var refreshes = 0
        private set

    override fun refresh() {
        refreshes++
    }
}
