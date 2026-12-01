plugins {
    alias(libs.plugins.reels.android.library)
    alias(libs.plugins.reels.android.compose)
}

dependencies {
    api(project(":core:designsystem"))
    api(project(":core:model"))
    implementation(libs.androidx.lifecycle.runtime.compose)
}
