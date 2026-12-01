package com.nakibul.hassan.reelsblocker.core.common

import com.nakibul.hassan.reelsblocker.core.common.logging.NoOpLogger
import com.nakibul.hassan.reelsblocker.core.common.telemetry.CrashKey
import com.nakibul.hassan.reelsblocker.core.common.telemetry.NoOpCrashReporter
import com.nakibul.hassan.reelsblocker.core.common.telemetry.NoOpHealthSignals
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Test

class NoOpImplementationsTest {
    @Test
    fun `release logger never evaluates message lambdas`() {
        var evaluated = false
        val message = {
            evaluated = true
            "secret"
        }
        NoOpLogger.debug("tag", message)
        NoOpLogger.warn("tag", IllegalStateException(), message)
        NoOpLogger.error("tag", null, message)
        assertFalse(evaluated)
    }

    @Test
    fun `no-op telemetry accepts calls without side effects`() {
        NoOpCrashReporter.setCollectionEnabled(true)
        NoOpCrashReporter.recordNonFatal(IllegalStateException())
        NoOpCrashReporter.setKey(CrashKey.RulesVersion, "1")
        NoOpHealthSignals.detectionEscalated(1, "com.example")
        assertEquals("rules_version", CrashKey.RulesVersion.wireName)
    }
}
