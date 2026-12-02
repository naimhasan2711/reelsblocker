plugins {
    alias(libs.plugins.reels.android.library)
    alias(libs.plugins.reels.android.compose)
}

dependencies {
    api(platform(libs.androidx.compose.bom))
    api(libs.androidx.compose.foundation)
    api(libs.androidx.compose.material3)
    api(libs.androidx.compose.animation)
    api(libs.androidx.compose.ui)
    api(libs.androidx.compose.runtime)
    // Liquid glass for the dock and top bars (ADR-047); wrapped by component/GlassState.kt.
    implementation(libs.haze)
    implementation(libs.haze.glass)
}
