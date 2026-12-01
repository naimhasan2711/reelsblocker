plugins {
    alias(libs.plugins.reels.jvm.library)
}

dependencies {
    api(project(":core:model"))
    api(project(":core:common"))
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
