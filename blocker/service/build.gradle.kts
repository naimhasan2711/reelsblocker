plugins {
    alias(libs.plugins.reels.android.library)
    alias(libs.plugins.reels.android.compose)
    alias(libs.plugins.reels.android.hilt)
}

dependencies {
    implementation(project(":blocker:engine"))
    implementation(project(":core:domain"))
    implementation(project(":core:designsystem"))
    implementation(project(":core:ui"))
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.androidx.work.runtime)
    implementation(libs.androidx.hilt.work)
    ksp(libs.androidx.hilt.compiler)

    testImplementation(project(":core:testing"))
    testImplementation(libs.androidx.work.testing)
}
