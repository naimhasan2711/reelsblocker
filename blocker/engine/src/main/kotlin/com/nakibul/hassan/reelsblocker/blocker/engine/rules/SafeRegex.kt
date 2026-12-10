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

    /** A quantified group with alternatives, e.g. (a|ab)* or (a|a)+: overlapping branches backtrack. */
    private val quantifiedAlternation = Regex("""\((?:[^()\\]|\\.)*\|(?:[^()\\]|\\.)*\)\s*[*+?{]""")

    /** A counted repeat with a large bound, e.g. a{1,5000}: slow even without nesting. */
    private val largeRepeat = Regex("""\{\d*,?(\d{3,})\}""")

    /** Unbounded quantifiers: *, + and {n,}. More than a few adjacent ones (.*.*.*) backtrack badly. */
    private val unbounded = Regex("""(?<!\\)[*+]|\{\d+,\}""")
    private const val MAX_UNBOUNDED = 3

    /** A group that itself contains a quantifier and is followed by another quantifier, e.g. (a+)+ */
    private val nestedQuantifier = Regex("""\((?:[^()\\]|\\.)*[*+?}](?:[^()\\]|\\.)*\)\s*[*+?{]""")

    fun validate(pattern: String): String? {
        if (pattern.isEmpty()) return "empty pattern"
        if (pattern.length > MAX_PATTERN_LENGTH) return "pattern longer than $MAX_PATTERN_LENGTH"
        if (forbidden.any { it.containsMatchIn(pattern) }) return "unsupported construct"
        if (nestedQuantifier.containsMatchIn(pattern)) return "nested quantifier"
        if (quantifiedAlternation.containsMatchIn(pattern)) return "quantified alternation"
        if (largeRepeat.containsMatchIn(pattern)) return "repeat bound over 99"
        if (unbounded.findAll(pattern).count() > MAX_UNBOUNDED) return "more than $MAX_UNBOUNDED unbounded quantifiers"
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
