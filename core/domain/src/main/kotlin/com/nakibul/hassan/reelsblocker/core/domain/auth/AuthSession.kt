package com.nakibul.hassan.reelsblocker.core.domain.auth

import com.nakibul.hassan.reelsblocker.core.common.time.TimeSource
import com.nakibul.hassan.reelsblocker.core.domain.repository.PinRepository
import java.time.Duration
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.first

/**
 * Short-lived proof that the user entered their PIN (F10). In memory only and measured on the
 * monotonic clock, so it can't be stretched by changing the time and ends with the process.
 * Without a PIN there is nothing to prove, so every check passes.
 */
@Singleton
class AuthSession
@Inject
constructor(private val pins: PinRepository, private val time: TimeSource) {
    @Volatile private var validUntil: Duration? = null

    suspend fun isAuthenticated(): Boolean {
        if (!pins.isSet.first()) return true
        val until = validUntil ?: return false
        return time.elapsedRealtime() < until
    }

    fun grant() {
        validUntil = time.elapsedRealtime().plus(SESSION)
    }

    fun revoke() {
        validUntil = null
    }

    companion object {
        val SESSION: Duration = Duration.ofMinutes(5)
    }
}
