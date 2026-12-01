plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.android.library) apply false
    alias(libs.plugins.kotlin.jvm) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.kotlin.serialization) apply false
    alias(libs.plugins.ksp) apply false
    alias(libs.plugins.hilt) apply false
    alias(libs.plugins.room) apply false
    alias(libs.plugins.detekt) apply false
    alias(libs.plugins.ktlint) apply false
    alias(libs.plugins.kover)
    alias(libs.plugins.cyclonedx)
}

// Aggregated coverage across all modules (docs/ARCHITECTURE.md, Section 8 quality gates).
dependencies {
    listOf(
        ":app",
        ":core:common",
        ":core:model",
        ":core:domain",
        ":core:data",
        ":core:datastore",
        ":core:database",
        ":core:network",
        ":core:security",
        ":core:designsystem",
        ":core:ui",
        ":feature:home",
        ":feature:onboarding",
        ":feature:schedule",
        ":feature:allowance",
        ":feature:lock",
        ":feature:stats",
        ":feature:settings",
        ":feature:blocked",
        ":blocker:engine",
        ":blocker:service",
    ).forEach { kover(project(it)) }
}

// Overall coverage gate (brief §8: ≥ 70 %). Ratcheted per phase — see docs/BACKLOG.md "Coverage ratchet".
kover {
    reports {
        verify {
            rule("Overall line coverage") {
                minBound(providers.gradleProperty("reels.coverage.overallMin").get().toInt())
            }
        }
    }
}
