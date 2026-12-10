package com.nakibul.hassan.reelsblocker.blocker.engine

import java.io.File
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/**
 * Android compiles regexes with ICU, which is stricter than the desktop Java engine these tests run
 * on. A bare "}" passed every unit test and then crashed the blocker on every start (ADR-068). This
 * test reads every regex literal in the app's main sources and applies ICU's brace rules: "{" must
 * open a {n}, {n,} or {n,m} repeat, and "}" may only close one. Escape a literal brace as \{ or \}.
 */
class AndroidRegexCompatibilityTest {
    @Test
    fun `the brace rules catch the pattern that crashed the blocker`() {
        assertNotNull(icuBraceProblem("""\{\d*,?(\d{3,})}"""))
        assertNotNull(icuBraceProblem("""\{\d+,}"""))
        assertNotNull(icuBraceProblem("""a{b"""))
        assertNull(icuBraceProblem("""\{\d*,?(\d{3,})\}"""))
        assertNull(icuBraceProblem("""/shorts/[A-Za-z0-9_-]{6,}"""))
        assertNull(icuBraceProblem("""\d{2,4}x{3}[{}]"""))
    }

    @Test
    fun `every regex literal in the main sources compiles on Android`() {
        val literals = mainSources().flatMap { file -> regexLiterals(file.readText()).map { file.name to it } }
        assertTrue(
            literals.size >= MIN_EXPECTED_LITERALS,
            "found only ${literals.size} regex literals; is the scan broken?"
        )
        val problems =
            literals.mapNotNull { (file, pattern) -> icuBraceProblem(pattern)?.let { "$file: $pattern ($it)" } }
        assertEquals(emptyList<String>(), problems)
    }

    private fun mainSources(): List<File> {
        val root = generateSequence(File("").absoluteFile) {
            it.parentFile
        }.first { File(it, "settings.gradle.kts").exists() }
        return root
            .walkTopDown()
            .onEnter { it.name != "build" && !it.name.startsWith(".") }
            .filter { it.extension == "kt" && it.invariantSeparatorsPath.contains("/src/main/") }
            .toList()
    }

    /** Patterns passed to `Regex(...)` or `.toRegex()` as string literals, unescaped. */
    private fun regexLiterals(source: String): List<String> {
        val raw = Regex("\"\"\"(.*?)\"\"\"", RegexOption.DOT_MATCHES_ALL)
        val plain = Regex("\"((?:[^\"\\\\\\n]|\\\\.)*)\"")
        val calls =
            listOf(
                Regex("Regex\\(\\s*(\"\"\".*?\"\"\"|\"(?:[^\"\\\\\\n]|\\\\.)*\")", RegexOption.DOT_MATCHES_ALL),
                Regex("(\"\"\".*?\"\"\"|\"(?:[^\"\\\\\\n]|\\\\.)*\")\\s*\\.toRegex\\(", RegexOption.DOT_MATCHES_ALL)
            )
        return calls.flatMap { call ->
            call.findAll(source).mapNotNull { match ->
                val literal = match.groupValues[1]
                raw.matchEntire(literal)?.groupValues?.get(1)
                    ?: plain.matchEntire(literal)?.groupValues?.get(1)?.let(::unescapeKotlin)
            }.filterNot { '$' in it && Regex("\\$\\{|\\$[a-zA-Z]").containsMatchIn(it) } // templates
                .toList()
        }
    }

    private fun unescapeKotlin(text: String): String =
        buildString {
            var i = 0
            while (i < text.length) {
                val c = text[i]
                if (c == '\\' && i + 1 < text.length) {
                    append(
                        when (val next = text[i + 1]) {
                            'n' -> '\n'
                            't' -> '\t'
                            else -> next
                        }
                    )
                    i += 2
                } else {
                    append(c)
                    i++
                }
            }
        }

    private companion object {
        const val MIN_EXPECTED_LITERALS = 10
    }
}

/**
 * ICU's brace rules: outside a character class, "{" must start a repeat `{n}`, `{n,}` or `{n,m}`
 * and "}" may only end one. Returns the problem, or null when the pattern is fine.
 */
internal fun icuBraceProblem(pattern: String): String? {
    val repeat = Regex("""\{\d+(,\d*)?\}""")
    var i = 0
    var inClass = false
    while (i < pattern.length) {
        val c = pattern[i]
        when {
            c == '\\' -> i++

            // skip the escaped character

            inClass -> if (c == ']') inClass = false

            c == '[' -> {
                inClass = true
                // A "]" or "^]" right after "[" is a literal, not the end of the class.
                if (pattern.getOrNull(i + 1) == '^') i++
                if (pattern.getOrNull(i + 1) == ']') i++
            }

            c == '{' -> {
                val match = repeat.matchAt(pattern, i) ?: return "\"{\" at $i doesn't start a repeat; escape it as \\{"
                i = match.range.last
            }

            c == '}' -> return "bare \"}\" at $i; escape it as \\}"
        }
        i++
    }
    return null
}
