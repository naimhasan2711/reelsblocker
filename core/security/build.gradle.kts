plugins {
    alias(libs.plugins.reels.android.library)
    alias(libs.plugins.reels.android.hilt)
}

dependencies {
    implementation(project(":core:common"))

    testImplementation(project(":core:testing"))
}
