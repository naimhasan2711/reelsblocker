plugins {
    alias(libs.plugins.reels.android.application)
    alias(libs.plugins.reels.android.compose)
    alias(libs.plugins.reels.android.hilt)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.roborazzi)
}

/** One process per group in ScreenshotTest.kt. */
val screenshotForks = 3

/** Whether the upload signing key is configured (set in signingConfigs below). */
var hasUploadKey = false

android {
    namespace = "com.nakibul.hassan.reelsblocker"

    defaultConfig {
        applicationId = "com.nakibul.hassan.reelsblocker"
        // versionCode scheme: MAJOR*1_000_000 + MINOR*10_000 + PATCH*100 + BUILD (docs/RELEASE.md)
        versionCode = 1_000_000
        versionName = "1.0.0"
    }

    signingConfigs {
        // Upload key comes only from CI secrets (THREAT_MODEL E3). Never commit keystores.
        val storePath = providers.environmentVariable("REELS_UPLOAD_STORE_FILE").orNull
        hasUploadKey = storePath != null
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

// A release built without the upload key used to come out silently unsigned. Now it fails, unless
// -Preels.allowUnsigned=true says an unsigned local release is what you want.
val allowUnsigned = providers.gradleProperty("reels.allowUnsigned").orNull == "true"
tasks.matching { it.name == "packageRelease" || it.name == "signReleaseBundle" }.configureEach {
    // Plain values, so the task action holds no reference to the build script (configuration cache).
    val signed = hasUploadKey
    val unsignedOk = allowUnsigned
    doFirst {
        if (!signed && !unsignedOk) {
            throw GradleException(
                "No upload key: set REELS_UPLOAD_STORE_FILE and its passwords (docs/RELEASE.md), " +
                    "or pass -Preels.allowUnsigned=true for an unsigned local build."
            )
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

// The screenshot classes are slow and independent: run them side by side, in separate processes.
tasks.withType<Test>().configureEach { maxParallelForks = screenshotForks }
