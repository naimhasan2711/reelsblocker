package com.nakibul.hassan.reelsblocker.buildlogic

import com.android.build.api.dsl.CompileOptions
import com.android.build.api.dsl.Lint
import org.gradle.api.Project
import org.gradle.kotlin.dsl.dependencies

internal fun CompileOptions.configureJava() {
    sourceCompatibility = JAVA_VERSION
    targetCompatibility = JAVA_VERSION
}

/**
 * Lint policy: abort on errors; security-relevant checks are promoted to errors
 * (THREAT_MODEL S1, E1, I3). Version-freshness checks are disabled because Renovate owns updates.
 */
internal fun Lint.configureReelsLint() {
    abortOnError = true
    checkReleaseBuilds = true
    warningsAsErrors = false
    error +=
        setOf(
            "ExportedService",
            "ExportedReceiver",
            "ExportedContentProvider",
            "ExportedPreferenceActivity",
            "UnprotectedSMSBroadcastReceiver",
            "UnsafeProtectedBroadcastReceiver",
            "HardcodedDebugMode",
            "SetJavaScriptEnabled",
            "AddJavascriptInterface",
            "TrustAllX509TrustManager",
            "BadHostnameVerifier",
            "SSLCertificateSocketFactoryGetInsecure",
            "SSLCertificateSocketFactoryCreateSocket",
            "UnsafeIntentLaunch",
            "UnsafeImplicitIntentLaunch",
            "MutableImplicitPendingIntent",
            "PackagedPrivateKey",
            "SecureRandom",
            "WorldReadableFiles",
            "WorldWriteableFiles",
            "InsecureBaseConfiguration",
            "UnspecifiedImmutableFlag",
            "QueryAllPackagesPermission",
            "AllowBackup",
            "DataExtractionRules",
            "HardcodedText",
            "MissingTranslation",
        )
    disable +=
        setOf(
            "GradleDependency",
            "NewerVersionAvailable",
            "AndroidGradlePluginVersion",
            "OldTargetApi",
            "ObsoleteLintCustomCheck",
        )
}

internal fun Project.addAndroidUnitTestDependencies() {
    dependencies {
        add("testImplementation", libs.library("junit4"))
        add("testImplementation", libs.library("robolectric"))
        add("testImplementation", libs.library("mockk"))
        add("testImplementation", libs.library("turbine"))
        add("testImplementation", libs.library("kotlinx-coroutines-test"))
        add("testImplementation", libs.library("androidx-test-ext-junit"))
    }
}
