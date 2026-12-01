plugins {
    alias(libs.plugins.reels.jvm.library)
}

dependencies {
    api(project(":core:common"))
    api(project(":core:model"))
    api(project(":core:domain"))
    api(project(":blocker:engine"))
    api(libs.kotlinx.coroutines.test)
    api(platform(libs.junit5.bom))
    api(libs.junit5.jupiter)
    api(libs.junit4)
}
