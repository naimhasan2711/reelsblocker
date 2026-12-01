package com.nakibul.hassan.reelsblocker.core.common.result

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class OutcomeTest {
    private val success: Outcome<Int, String> = Outcome.Success(2)
    private val failure: Outcome<Int, String> = Outcome.Failure("boom")

    @Test
    fun `map transforms success and keeps failure`() {
        assertEquals(Outcome.Success(4), success.map { it * 2 })
        assertEquals(failure, failure.map { it * 2 })
    }

    @Test
    fun `mapError transforms failure and keeps success`() {
        assertEquals(Outcome.Failure(4), failure.mapError { it.length })
        assertEquals(success, success.mapError { it.length })
    }

    @Test
    fun `getOrNull and getOrElse`() {
        assertEquals(2, success.getOrNull())
        assertNull(failure.getOrNull())
        assertEquals(4, failure.getOrElse { it.length })
        assertEquals(2, success.getOrElse { -1 })
    }
}
