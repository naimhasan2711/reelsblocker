plugins {
    alias(libs.plugins.reels.android.library)
    alias(libs.plugins.reels.android.hilt)
}

dependencies {
    api(project(":core:domain"))
    api(project(":blocker:engine"))
    implementation(project(":core:datastore"))
    implementation(project(":core:database"))
    implementation(project(":core:network"))
    implementation(project(":core:security"))
    implementation(libs.androidx.core.ktx)
    implementation(libs.kotlinx.coroutines.android)

    testImplementation(project(":core:testing"))
    testImplementation(libs.kotlinx.serialization.protobuf)
    testImplementation(libs.tink.android)
}
