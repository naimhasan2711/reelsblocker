package com.nakibul.hassan.reelsblocker.core.security

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PinHasherTest {
    private val hasher = PinHasher()

    @Test
    fun hashesAreSaltedAndVerifiable() {
        val first = hasher.hash("2468")
        val second = hasher.hash("2468")
        assertEquals(PinHasher.ITERATIONS, first.iterations)
        assertEquals(32, first.hash.size)
        assertNotEquals(first.salt.toList(), second.salt.toList())
        assertNotEquals(first.hash.toList(), second.hash.toList())
        assertTrue(hasher.matches("2468", first))
        assertFalse(hasher.matches("2469", first))
    }

    @Test
    fun emptyOrBrokenRecordsNeverMatch() {
        assertFalse(hasher.matches("", PinHash(ByteArray(0), ByteArray(16), 1)))
        assertFalse(hasher.matches("2468", PinHash(ByteArray(32), ByteArray(0), 1)))
        assertFalse(hasher.matches("2468", PinHash(ByteArray(32), ByteArray(16), 0)))
    }
}
