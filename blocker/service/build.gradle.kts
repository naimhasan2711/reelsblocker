plugins {
    alias(libs.plugins.reels.android.library)
    alias(libs.plugins.reels.android.hilt)
}

dependencies {
    implementation(project(":blocker:engine"))
    implementation(project(":core:domain"))
    implementation(project(":core:designsystem"))
}
