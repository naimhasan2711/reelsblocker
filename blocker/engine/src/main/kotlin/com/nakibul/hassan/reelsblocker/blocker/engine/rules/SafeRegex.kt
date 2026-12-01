package com.nakibul.hassan.reelsblocker.blocker.engine.rules

/**
 * Guard for regexes that arrive in remote rules (THREAT_MODEL T-5, ADR-011). Java regex has no
 * timeout, so risky constructs are rejected up front and inputs are length-capped at match time.
 */
object SafeRegex {
    const val MAX_PATTERN_LENGTH = 256
    const val MAX_INPUT_LENGTH = 2048

    private val forbidden =
        listOf(
            Regex("""\\[1-9]"""), // backreferences
            Regex("""\\k<"""), // named backreferences
            Regex("""\(\?<?[=!]"""), // lookahead / lookbehind
            Regex("""\(\?>"""), // atomic groups
            Regex("""[*+?}]\+""") // possessive quantifiers
        )

    /** A group that itself contains a quantifier and is followed by another quantifier, e.g. (a+)+ */
    private val nestedQuantifier = Regex("""\((?:[^()\\]|\\.)*[*+?}](?:[^()\\]|\\.)*\)\s*[*+?{]""")

    fun validate(pattern: String): String? {
        if (pattern.isEmpty()) return "empty pattern"
        if (pattern.length > MAX_PATTERN_LENGTH) return "pattern longer than $MAX_PATTERN_LENGTH"
        if (forbidden.any { it.containsMatchIn(pattern) }) return "unsupported construct"
        if (nestedQuantifier.containsMatchIn(pattern)) return "nested quantifier"
        return runCatching { Regex(pattern) }.exceptionOrNull()?.let { "invalid syntax" }
    }

    fun compile(pattern: String): Regex {
        require(validate(pattern) == null) { "unsafe pattern" }
        return Regex(pattern)
    }

    fun containsMatch(
        regex: Regex,
        input: String
    ): Boolean = regex.containsMatchIn(input.take(MAX_INPUT_LENGTH))
}
