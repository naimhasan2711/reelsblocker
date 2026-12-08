package com.nakibul.hassan.reelsblocker.core.domain.usecase

import com.nakibul.hassan.reelsblocker.core.domain.repository.PolicyRepository
import com.nakibul.hassan.reelsblocker.core.domain.repository.TimeChangeSignal
import com.nakibul.hassan.reelsblocker.core.domain.repository.UsageCounterRepository
import com.nakibul.hassan.reelsblocker.core.domain.state.BlockingStateCalculator
import com.nakibul.hassan.reelsblocker.core.model.BlockingState
import com.nakibul.hassan.reelsblocker.core.model.BlockingStates
import com.nakibul.hassan.reelsblocker.core.model.ShortsPlatform
import java.time.Duration
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.transformLatest

/**
 * Live blocking state shared by UI, service, tile and widget (brief §3.4). Re-evaluates when data
 * changes, when the clock/zone changes, and exactly when the calculator says the state can next
 * change (e.g. the activation delay ends) — no polling timer.
 */
class ObserveBlockingStateUseCase
@Inject
constructor(
    private val policies: PolicyRepository,
    private val counters: UsageCounterRepository,
    private val timeChanges: TimeChangeSignal,
    private val calculator: BlockingStateCalculator
) {
    /** One app's state (YouTube unless asked otherwise). */
    operator fun invoke(platform: ShortsPlatform = ShortsPlatform.YouTube): Flow<BlockingState> =
        all().map { it.of(platform) }.distinctUntilChanged()

    /** Every app's state, re-evaluated when the earliest of them can change (ADR-053). */
    @OptIn(ExperimentalCoroutinesApi::class)
    fun all(): Flow<BlockingStates> =
        combine(
            policies.policy,
            counters.counter,
            timeChanges.changes.onStart { emit(Unit) }
        ) { policy, counter, _ -> policy to counter }
            .transformLatest { (policy, counter) ->
                while (true) {
                    val youtube = calculator.evaluate(policy, counter, ShortsPlatform.YouTube)
                    val instagram = calculator.evaluate(policy, counter, ShortsPlatform.Instagram)
                    val facebook = calculator.evaluate(policy, counter, ShortsPlatform.Facebook)
                    val tiktok = calculator.evaluate(policy, counter, ShortsPlatform.TikTok)
                    emit(BlockingStates(youtube.state, instagram.state, facebook.state, tiktok.state))
                    val wait =
                        listOfNotNull(youtube.recheckIn, instagram.recheckIn, facebook.recheckIn, tiktok.recheckIn)
                            .minOrNull()
                            ?: awaitCancellation()
                    delay(wait.coerceIn(MIN_RECHECK, MAX_RECHECK).toMillis())
                }
            }.distinctUntilChanged()

    companion object {
        private val MIN_RECHECK: Duration = Duration.ofMillis(10)

        /** Upper bound so long waits still pick up reboots and checkpoint drift. */
        private val MAX_RECHECK: Duration = Duration.ofMinutes(15)
    }
}

private fun Duration.coerceIn(
    min: Duration,
    max: Duration
): Duration =
    when {
        this < min -> min
        this > max -> max
        else -> this
    }
