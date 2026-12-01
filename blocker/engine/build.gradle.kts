plugins {
    alias(libs.plugins.reels.jvm.library)
    alias(libs.plugins.kotlin.serialization)
}

dependencies {
    api(project(":core:model"))
    implementation(project(":core:common"))
    implementation(libs.kotlinx.serialization.json)
    testImplementation(project(":core:testing"))
}

// Brief §8: ≥ 85 % line coverage for pure decision logic (engine targets 90 % in Phase 1).
kover {
    reports {
        verify {
            rule("Pure logic line coverage") { minBound(85) }
        }
    }
}
