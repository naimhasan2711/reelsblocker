plugins {
    alias(libs.plugins.reels.android.application)
    alias(libs.plugins.reels.android.compose)
    alias(libs.plugins.reels.android.hilt)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.roborazzi)
}

android {
    namespace = "com.nakibul.hassan.reelsblocker"

    defaultConfig {
        applicationId = "com.nakibul.hassan.reelsblocker"
        // versionCode scheme: MAJOR*1_000_000 + MINOR*10_000 + PATCH*100 + BUILD (docs/RELEASE.md)
        versionCode = 2_000
        versionName = "0.2.0"
    }

    signingConfigs {
        // Upload key comes only from CI secrets (THREAT_MODEL E3). Never commit keystores.
        val storePath = providers.environmentVariable("REELS_UPLOAD_STORE_FILE").orNull
        if (storePath != null) {
            create("upload") {
                storeFile = file(storePath)
                storePassword = providers.environmentVariable("REELS_UPLOAD_STORE_PASSWORD").get()
                keyAlias = providers.environmentVariable("REELS_UPLOAD_KEY_ALIAS").get()
                keyPassword = providers.environmentVariable("REELS_UPLOAD_KEY_PASSWORD").get()
            }
        }
    }

    buildTypes {
        debug {
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
        }
        release {
            signingConfig = signingConfigs.findByName("upload")
        }
    }
}

dependencies {
    implementation(project(":core:common"))
    implementation(project(":core:designsystem"))
    implementation(project(":core:ui"))
    implementation(project(":core:data"))
    implementation(project(":blocker:service"))
    implementation(project(":feature:home"))
    implementation(project(":feature:onboarding"))
    implementation(project(":feature:settings"))
    implementation(project(":feature:schedule"))
    implementation(project(":feature:lock"))
    implementation(project(":feature:stats"))

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.core.splashscreen)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.hilt.navigation.compose)
    implementation(libs.androidx.profileinstaller)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.androidx.work.runtime)
    implementation(libs.androidx.hilt.work)
    ksp(libs.androidx.hilt.compiler)

    testImplementation(project(":core:testing"))
    testImplementation(libs.roborazzi)
    testImplementation(libs.roborazzi.compose)

    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.test.ext.junit)
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
}
