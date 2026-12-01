plugins {
    alias(libs.plugins.reels.android.library)
    alias(libs.plugins.reels.android.hilt)
}

dependencies {
    api(project(":core:domain"))
    implementation(project(":core:datastore"))
    implementation(project(":core:database"))
    implementation(project(":core:network"))
    implementation(project(":core:security"))
    implementation(project(":blocker:engine"))
}
