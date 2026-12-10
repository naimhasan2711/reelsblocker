package com.nakibul.hassan.reelsblocker.blocker.engine.rules

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource

class SafeRegexTest {
    @ParameterizedTest
    @ValueSource(strings = ["""(^|[/.])youtube\.com/shorts/""", """/shorts/[A-Za-z0-9_-]{6,}""", "a|b", """\d{2,4}"""])
    fun `simple patterns are accepted`(pattern: String) {
        assertNull(SafeRegex.validate(pattern))
    }

    @ParameterizedTest
    @ValueSource(
        strings = [
            "(a+)+", "(a*)*b", "(x+){2,}", """(\w+\s?)*$""", """(a)\1""", """(?<n>a)\k<n>""", "(?=a)", "(?!a)",
            "(?<=a)b", "(?<!a)b", "(?>a+)", "a++", "a*+", "[unclosed", "",
            // ADR-068: overlapping alternatives, huge repeat bounds, chains of unbounded quantifiers
            "(a|ab)*", "(a|a)+c", "a{1,5000}", "x{100}", ".*a.*b.*c.*d"
        ]
    )
    fun `risky or broken patterns are rejected`(pattern: String) {
        assertNotNull(SafeRegex.validate(pattern))
    }

    @Test
    fun `long patterns are rejected`() {
        assertEquals("pattern longer than 256", SafeRegex.validate("a".repeat(257)))
    }

    @Test
    fun `compile refuses unsafe input and inputs are length-capped`() {
        assertThrows(IllegalArgumentException::class.java) { SafeRegex.compile("(a+)+") }
        val regex = SafeRegex.compile("zz$")
        assertFalse(SafeRegex.containsMatch(regex, "a".repeat(SafeRegex.MAX_INPUT_LENGTH) + "zz"))
        assertTrue(SafeRegex.containsMatch(regex, "abczz"))
    }
}
