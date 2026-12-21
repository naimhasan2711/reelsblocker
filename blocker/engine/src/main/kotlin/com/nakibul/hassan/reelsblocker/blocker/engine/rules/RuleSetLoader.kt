package com.nakibul.hassan.reelsblocker.blocker.engine.rules

import com.nakibul.hassan.reelsblocker.core.common.result.Outcome
import java.time.LocalDate
import java.time.format.DateTimeParseException
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

sealed interface RuleSetError {
    data object Malformed : RuleSetError

    data class Invalid(val problems: List<String>) : RuleSetError

    /** The rules need a newer app (brief §4.2: `minAppVersion`). */
    data class RequiresNewerApp(val minAppVersion: Int) : RuleSetError

    /** Rollback protection: only strictly newer versions are accepted (THREAT_MODEL T-4). */
    data class NotNewer(val current: Int, val candidate: Int) : RuleSetError

    /** Remote rules may only name apps and browsers the app already knows (ADR-068). */
    data class UnknownPackages(val packages: Set<String>) : RuleSetError

    /** Remote rules without an expiry date, or past it (ADR-068). */
    data object Expired : RuleSetError
}

/**
 * Parses and validates rule sets. Signature verification happens before this, in `core:network`
 * (Phase 4); this layer enforces schema, safety limits, `minAppVersion` and monotonic versions.
 */
object RuleSetLoader {
    private val json =
        Json {
            ignoreUnknownKeys = true
            classDiscriminator = "type"
        }

    fun parse(
        text: String,
        appVersionCode: Int
    ): Outcome<DetectionRuleSet, RuleSetError> {
        val ruleSet = decode(text) ?: return Outcome.Failure(RuleSetError.Malformed)
        val problems = RuleSetValidator.problems(ruleSet)
        return when {
            problems.isNotEmpty() -> Outcome.Failure(RuleSetError.Invalid(problems))

            ruleSet.minAppVersion > appVersionCode -> Outcome.Failure(
                RuleSetError.RequiresNewerApp(ruleSet.minAppVersion)
            )

            else -> Outcome.Success(ruleSet)
        }
    }

    private fun decode(text: String): DetectionRuleSet? {
        if (text.length > MAX_DOCUMENT_CHARS) return null
        return try {
            json.decodeFromString(DetectionRuleSet.serializer(), text)
        } catch (_: SerializationException) {
            null
        } catch (_: IllegalArgumentException) {
            null
        }
    }

    /** Accepts [candidate] only if it is newer than [current] (null = nothing installed yet). */
    fun accept(
        candidate: DetectionRuleSet,
        current: DetectionRuleSet?
    ): Outcome<DetectionRuleSet, RuleSetError> =
        if (current != null && candidate.version <= current.version) {
            Outcome.Failure(RuleSetError.NotNewer(current.version, candidate.version))
        } else {
            Outcome.Success(candidate)
        }

    /**
     * Extra checks for signed remote rules (ADR-068), after [accept]:
     * - every package must already be in the bundled rules, which match the packages the manifest
     *   and the accessibility config declare, so a leaked key can't point the service at another app;
     * - the rules must carry an expiry date that hasn't passed, and isn't more than [MAX_LIFETIME_DAYS]
     *   away, so a signed file can't stay valid forever.
     */
    fun acceptRemote(
        candidate: DetectionRuleSet,
        current: DetectionRuleSet?,
        bundled: DetectionRuleSet,
        today: LocalDate
    ): Outcome<DetectionRuleSet, RuleSetError> {
        val newer = accept(candidate, current)
        if (newer !is Outcome.Success) return newer
        val unknown = candidate.packages - bundled.packages
        return when {
            unknown.isNotEmpty() -> Outcome.Failure(RuleSetError.UnknownPackages(unknown))
            !isFresh(candidate, today) -> Outcome.Failure(RuleSetError.Expired)
            else -> newer
        }
    }

    /** Whether remote [ruleSet] may still be used on [today]. */
    fun isFresh(
        ruleSet: DetectionRuleSet,
        today: LocalDate
    ): Boolean {
        val expires = ruleSet.expiresOn?.let(::parseDate) ?: return false
        return !expires.isBefore(today) && !expires.isAfter(today.plusDays(MAX_LIFETIME_DAYS))
    }

    internal fun parseDate(text: String): LocalDate? =
        try {
            LocalDate.parse(text)
        } catch (_: DateTimeParseException) {
            null
        }

    /** A signed rules file is valid for at most this long. */
    const val MAX_LIFETIME_DAYS = 400L

    fun encode(ruleSet: DetectionRuleSet): String = json.encodeToString(DetectionRuleSet.serializer(), ruleSet)

    /** Rule documents are small; anything bigger is rejected before parsing. */
    const val MAX_DOCUMENT_CHARS = 256 * 1024
}

/** Schema and safety checks (THREAT_MODEL T-5). Returns human-readable problems; empty = valid. */
object RuleSetValidator {
    /** Remote rules can never treat anything but these hosts as YouTube. */
    val ALLOWED_YOUTUBE_HOSTS = setOf("youtube.com", "youtu.be", "youtube-nocookie.com")

    /** Remote rules can never treat anything but these hosts as Instagram (ADR-051). */
    val ALLOWED_INSTAGRAM_HOSTS = setOf("instagram.com")

    /** Remote rules can never treat anything but these hosts as Facebook (ADR-058). */
    val ALLOWED_FACEBOOK_HOSTS = setOf("facebook.com")

    /** Remote rules can never treat anything but these hosts as TikTok (ADR-059). */
    val ALLOWED_TIKTOK_HOSTS = setOf("tiktok.com", "douyin.com")

    private const val MAX_TARGETS = 64
    private const val MAX_SIGNALS = 16
    private const val MAX_CONTAINS = 64
    private const val MAX_TRAILING_NUMBERS = 4
    private val packagePattern = Regex("""[a-zA-Z][a-zA-Z0-9_]*(\.[a-zA-Z][a-zA-Z0-9_]*)+""")
    private val viewIdPattern = Regex("""[a-zA-Z][a-zA-Z0-9_]*""")
    private val classPattern = Regex("""[a-zA-Z][a-zA-Z0-9_]*(\.[a-zA-Z][a-zA-Z0-9_$]*)+""")

    /** HTML ids and Compose test tags may also contain hyphens and dots. */
    private val tagPattern = Regex("""[a-zA-Z][a-zA-Z0-9_.-]{0,63}""")

    /**
     * APP targets must be YouTube clients (a package segment named "youtube", e.g. ReVanced) or
     * Instagram's or Facebook's own app ([INSTAGRAM_APP_PACKAGES], [FACEBOOK_APP_PACKAGES]).
     */
    private val youtubeClientPattern = Regex("""(^|\.)youtube(\.|$)""")

    fun problems(ruleSet: DetectionRuleSet): List<String> =
        buildList {
            if (ruleSet.version < 1) add("version must be >= 1")
            if (ruleSet.minAppVersion < 1) add("minAppVersion must be >= 1")
            ruleSet.expiresOn?.let { if (RuleSetLoader.parseDate(it) == null) add("expiresOn must be an ISO date") }
            addAll(siteProblems("youtube", ruleSet.youtube, ALLOWED_YOUTUBE_HOSTS))
            ruleSet.instagram?.let { addAll(siteProblems("instagram", it, ALLOWED_INSTAGRAM_HOSTS)) }
            ruleSet.facebook?.let { addAll(siteProblems("facebook", it, ALLOWED_FACEBOOK_HOSTS)) }
            ruleSet.tiktok?.let { addAll(siteProblems("tiktok", it, ALLOWED_TIKTOK_HOSTS)) }
            // Only TikTok's own site may be blocked whole.
            if (listOfNotNull(ruleSet.youtube, ruleSet.instagram, ruleSet.facebook).any { it.wholeSite }) {
                add("only tiktok may set wholeSite")
            }
            if (ruleSet.targets.isEmpty()) add("no targets")
            if (ruleSet.targets.size > MAX_TARGETS) add("too many targets")
            val duplicates = ruleSet.targets.groupBy { it.packageName }.filterValues { it.size > 1 }.keys
            if (duplicates.isNotEmpty()) add("duplicate targets: $duplicates")
            ruleSet.targets.forEach { addAll(targetProblems(it)) }
        }

    private fun siteProblems(
        site: String,
        rule: SiteUrlRule,
        allowedHosts: Set<String>
    ): List<String> =
        buildList {
            if (rule.hostSuffixes.isEmpty()) add("$site.hostSuffixes is empty")
            rule.hostSuffixes
                .filterNot { it.lowercase() in allowedHosts }
                .forEach { add("host '$it' is not an allowed $site host") }
            if (rule.shortsPathPrefixes.isEmpty() && !rule.wholeSite) add("$site.shortsPathPrefixes is empty")
            rule.shortsPathPrefixes
                .filterNot { it.startsWith("/") && it.length > 1 }
                .forEach { add("path prefix '$it' must start with '/'") }
            rule.shortsUrlPatterns.forEach { pattern ->
                SafeRegex.validate(pattern)?.let { add("unsafe url pattern: $it") }
            }
            if (rule.webShortsIds.size > MAX_SIGNALS) add("too many webShortsIds")
            rule.webShortsIds.filterNot { tagPattern.matches(it) }.forEach { add("invalid web id '$it'") }
        }

    // A flat checklist of independent rule checks, one line each: splitting it would scatter the rules.
    @Suppress("CyclomaticComplexMethod", "ComplexCondition")
    private fun targetProblems(target: TargetRule): List<String> =
        buildList {
            val pkg = target.packageName
            if (!packagePattern.matches(pkg)) add("invalid package '$pkg'")
            when (target) {
                is AppTarget -> {
                    if (target.detector != APP_SCREEN_DETECTOR_ID) add("$pkg: unknown detector '${target.detector}'")
                    if (!youtubeClientPattern.containsMatchIn(pkg) &&
                        pkg !in INSTAGRAM_APP_PACKAGES &&
                        pkg !in FACEBOOK_APP_PACKAGES &&
                        pkg !in TIKTOK_APP_PACKAGES
                    ) {
                        add("$pkg: APP targets must be YouTube, Instagram, Facebook or TikTok clients")
                    }
                    // Blocking a whole app is only allowed for TikTok, never for an arbitrary app.
                    if (target.signals.any { it.kind == SignalKind.ANY_SCREEN } && pkg !in TIKTOK_APP_PACKAGES) {
                        add("$pkg: ANY_SCREEN is only allowed for TikTok apps")
                    }
                    addAll(signalProblems(target))
                    target.feedViewIds.filterNot { validViewId(pkg, it) }.forEach { add("$pkg: invalid feed id '$it'") }
                    if (target.feedScrollClasses.size > MAX_SIGNALS) add("$pkg: too many feedScrollClasses")
                    target.feedScrollClasses.filterNot {
                        classPattern.matches(it)
                    }.forEach { add("$pkg: invalid feed scroll class '$it'") }
                    target.fingerprint?.let { addAll(fingerprintProblems(pkg, it)) }
                }

                is BrowserTarget -> {
                    if (target.detector != BROWSER_URL_DETECTOR_ID) add("$pkg: unknown detector '${target.detector}'")
                    if (target.urlBarIds.isEmpty()) add("$pkg: no urlBarIds")
                    target.urlBarIds.filterNot {
                        validViewId(pkg, it)
                    }.forEach { add("$pkg: invalid url bar id '$it'") }
                    if (target.urlBarTags.size > MAX_SIGNALS) add("$pkg: too many urlBarTags")
                    target.urlBarTags.filterNot {
                        tagPattern.matches(it)
                    }.forEach { add("$pkg: invalid url bar tag '$it'") }
                }
            }
        }

    // A flat checklist of independent rule checks, one line each: splitting it would scatter the rules.
    @Suppress("CyclomaticComplexMethod")
    private fun signalProblems(target: AppTarget): List<String> =
        buildList {
            val pkg = target.packageName
            if (target.signals.isEmpty()) add("$pkg: no signals")
            if (target.signals.size > MAX_SIGNALS) add("$pkg: too many signals")
            target.signals.forEach { signal ->
                if (signal.weight <= 0.0 || signal.weight > 1.0) add("$pkg: weight must be in (0, 1]")
                when (signal.kind) {
                    SignalKind.DESCRIPTION ->
                        if (signal.value.isBlank() ||
                            signal.value.length > MAX_CONTAINS
                        ) {
                            add("$pkg: invalid description")
                        }

                    SignalKind.ANY_SCREEN -> if (signal.value != "*") add("$pkg: ANY_SCREEN value must be '*'")

                    SignalKind.VIEW_ID, SignalKind.CONTENT_DESC_CONTAINS ->
                        if (!validViewId(pkg, signal.value)) add("$pkg: invalid view id '${signal.value}'")
                }
                if (signal.kind == SignalKind.CONTENT_DESC_CONTAINS) {
                    val needle = signal.contains
                    if (needle.isNullOrBlank() || needle.length > MAX_CONTAINS) add("$pkg: invalid 'contains'")
                }
            }
            val total = target.signals.sumOf { it.weight }
            if (target.threshold <= 0.0 || target.threshold > total) add("$pkg: threshold must be in (0, $total]")
        }

    private fun fingerprintProblems(
        pkg: String,
        rule: FingerprintRule
    ): List<String> =
        buildList {
            val needle = rule.descriptionContains
            if (needle != null) {
                if (needle.isBlank() || needle.length > MAX_CONTAINS) add("$pkg: invalid fingerprint description")
            } else if (!validViewId(pkg, rule.viewId)) {
                add("$pkg: invalid fingerprint view id")
            }
            if (rule.transform == FingerprintTransform.TRAILING_NUMBERS &&
                rule.keepLastNumbers !in 1..MAX_TRAILING_NUMBERS
            ) {
                add("$pkg: keepLastNumbers must be in 1..$MAX_TRAILING_NUMBERS")
            }
        }

    /** Short ids, or full ids that belong to the target's own package. */
    private fun validViewId(
        pkg: String,
        id: String
    ): Boolean {
        val marker = ":id/"
        if (!id.contains(marker)) return viewIdPattern.matches(id)
        return id.substringBefore(marker) == pkg && viewIdPattern.matches(id.substringAfter(marker))
    }
}

/** Expands a short view id ("url_bar") to the full resource name ("com.android.chrome:id/url_bar"). */
fun fullViewId(
    packageName: String,
    id: String
): String = if (id.contains(":id/")) id else "$packageName:id/$id"
