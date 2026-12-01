package com.nakibul.hassan.reelsblocker.buildlogic

import org.gradle.api.JavaVersion
import org.gradle.api.Project
import org.gradle.kotlin.dsl.withType
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.jetbrains.kotlin.gradle.tasks.KotlinJvmCompile

internal val JAVA_VERSION: JavaVersion = JavaVersion.VERSION_17

/** Kotlin compiler settings shared by JVM and Android modules. */
internal fun Project.configureKotlinCompiler() {
    val warningsAsErrors =
        providers.gradleProperty("reels.warningsAsErrors").map { it.toBoolean() }.orElse(false)
    tasks.withType<KotlinJvmCompile>().configureEach {
        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_17)
            allWarningsAsErrors.set(warningsAsErrors)
            optIn.add("kotlin.RequiresOptIn")
            freeCompilerArgs.addAll("-Xjsr305=strict")
        }
    }
}
