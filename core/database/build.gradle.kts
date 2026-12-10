plugins {
    alias(libs.plugins.reels.android.library)
    alias(libs.plugins.reels.android.hilt)
    alias(libs.plugins.reels.android.room)
}

dependencies {
    implementation(project(":core:model"))
    implementation(project(":core:common"))
    implementation(libs.kotlinx.coroutines.android)
    // StatsDatabase extends RoomDatabase, so Room is part of this module's API.
    api(libs.androidx.room.runtime)

    testImplementation(project(":core:testing"))
    testImplementation(libs.androidx.test.ext.junit)
}

android {
    // The exported schemas, for StatsMigrationTest.
    sourceSets["test"].assets.srcDir("$projectDir/schemas")
}
