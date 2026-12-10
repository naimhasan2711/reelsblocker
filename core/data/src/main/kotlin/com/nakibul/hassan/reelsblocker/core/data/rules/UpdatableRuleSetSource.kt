package com.nakibul.hassan.reelsblocker.core.data.rules

import com.nakibul.hassan.reelsblocker.blocker.engine.rules.BundledRules
import com.nakibul.hassan.reelsblocker.blocker.engine.rules.DetectionRuleSet
import com.nakibul.hassan.reelsblocker.blocker.engine.rules.RuleSetError
import com.nakibul.hassan.reelsblocker.blocker.engine.rules.RuleSetLoader
import com.nakibul.hassan.reelsblocker.blocker.engine.rules.RuleSetSource
import com.nakibul.hassan.reelsblocker.core.common.result.Outcome
import com.nakibul.hassan.reelsblocker.core.common.time.TimeSource
import com.nakibul.hassan.reelsblocker.core.data.repository.AppVersionCode
import com.nakibul.hassan.reelsblocker.core.domain.repository.RulesUpdateRepository
import com.nakibul.hassan.reelsblocker.core.model.RulesCheckResult
import com.nakibul.hassan.reelsblocker.core.model.RulesOrigin
import com.nakibul.hassan.reelsblocker.core.model.RulesStatus
import com.nakibul.hassan.reelsblocker.core.network.RemoteRulesFetcher
import com.nakibul.hassan.reelsblocker.core.network.RulesSignatureVerifier
import java.time.LocalDate
import java.time.ZoneOffset
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * The active detection rules (ADR-049): the newest of the bundled rules and the last accepted
 * signed remote rules. Remote rules are accepted only when the Ed25519 signature is valid, the
 * schema and safety checks pass, `minAppVersion` fits and the version is strictly newer
 * (THREAT_MODEL S4, T-4, T-5). Anything else leaves the active rules untouched.
 */
@Singleton
class UpdatableRuleSetSource
@Inject
constructor(
    private val appVersion: AppVersionCode,
    private val store: RemoteRulesStore,
    private val fetcher: RemoteRulesFetcher,
    private val verifier: RulesSignatureVerifier,
    private val time: TimeSource
) : RuleSetSource,
    RulesUpdateRepository {
    private val bundled = BundledRules.load(appVersion.value)
    private val stored =
        store.readEnvelope()?.let(::decodeTrusted)?.takeIf {
            RuleSetLoader.acceptRemote(it, bundled, bundled, today()) is Outcome.Success
        }
    private val active = MutableStateFlow(stored ?: bundled)
    private val statusState =
        MutableStateFlow(
            RulesStatus(
                version = active.value.version,
                origin = if (stored != null) RulesOrigin.REMOTE else RulesOrigin.BUNDLED,
                lastCheckedAt = store.lastCheckedAt()
            )
        )
    private val mutex = Mutex()

    override val rules: StateFlow<DetectionRuleSet> = active.asStateFlow()
    override val status: StateFlow<RulesStatus> = statusState.asStateFlow()

    override suspend fun checkForUpdate(): RulesCheckResult =
        mutex.withLock {
            dropIfExpired()
            val text = fetcher.fetch() ?: return RulesCheckResult.FAILED
            val verified = verifier.verify(text)
            if (verified !is Outcome.Success) return RulesCheckResult.FAILED
            val now = time.now().toEpochMilli()
            store.writeLastCheckedAt(now)
            statusState.update { it.copy(lastCheckedAt = now) }
            when (val parsed = RuleSetLoader.parse(verified.value.json, appVersion.value)) {
                is Outcome.Failure ->
                    if (parsed.error is RuleSetError.RequiresNewerApp) {
                        RulesCheckResult.UP_TO_DATE
                    } else {
                        RulesCheckResult.FAILED
                    }

                is Outcome.Success -> apply(parsed.value, verified.value.version, text)
            }
        }

    private fun apply(
        candidate: DetectionRuleSet,
        envelopeVersion: Int,
        text: String
    ): RulesCheckResult {
        if (candidate.version != envelopeVersion) return RulesCheckResult.FAILED
        when (val accepted = RuleSetLoader.acceptRemote(candidate, active.value, bundled, today())) {
            is Outcome.Success -> Unit

            is Outcome.Failure ->
                return if (accepted.error is RuleSetError.NotNewer) {
                    RulesCheckResult.UP_TO_DATE
                } else {
                    RulesCheckResult.FAILED
                }
        }
        store.writeEnvelope(text)
        active.value = candidate
        statusState.update { it.copy(version = candidate.version, origin = RulesOrigin.REMOTE) }
        return RulesCheckResult.UPDATED
    }

    /** Remote rules past their expiry date stop applying; the bundled rules take over (ADR-068). */
    private fun dropIfExpired() {
        val current = active.value
        if (current === bundled || RuleSetLoader.isFresh(current, today())) return
        active.value = bundled
        statusState.update { it.copy(version = bundled.version, origin = RulesOrigin.BUNDLED) }
    }

    private fun today(): LocalDate = time.now().atZone(ZoneOffset.UTC).toLocalDate()

    /** Re-verifies a stored envelope: a tampered or outdated file is simply ignored. */
    private fun decodeTrusted(text: String): DetectionRuleSet? {
        val verified = verifier.verify(text) as? Outcome.Success ?: return null
        val parsed = RuleSetLoader.parse(verified.value.json, appVersion.value) as? Outcome.Success ?: return null
        return parsed.value.takeIf { it.version == verified.value.version }
    }
}
