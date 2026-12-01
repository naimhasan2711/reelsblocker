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

// Brief §8 requires ≥ 85 %; Phase 1 exit criterion raised the engine gate to 90 %.
kover {
    reports {
        verify {
            rule("Engine line coverage") { minBound(90) }
        }
    }
}
