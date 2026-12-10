import com.nakibul.hassan.reelsblocker.buildlogic.CheckModuleGraphTask
import com.nakibul.hassan.reelsblocker.buildlogic.library
import com.nakibul.hassan.reelsblocker.buildlogic.libs
import com.nakibul.hassan.reelsblocker.buildlogic.version
import io.gitlab.arturbosch.detekt.Detekt
import io.gitlab.arturbosch.detekt.extensions.DetektExtension
import kotlinx.kover.gradle.plugin.dsl.KoverProjectExtension
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.api.artifacts.ProjectDependency
import org.gradle.kotlin.dsl.configure
import org.gradle.kotlin.dsl.dependencies
import org.gradle.kotlin.dsl.register
import org.gradle.kotlin.dsl.withType
import org.jlleitschuh.gradle.ktlint.KtlintExtension

/**
 * Applied to every module: ktlint, detekt (+formatting), Kover and the module-graph check.
 * All of them are wired into `check`.
 */
class QualityConventionPlugin : Plugin<Project> {
    override fun apply(target: Project) {
        with(target) {
            pluginManager.apply("org.jlleitschuh.gradle.ktlint")
            pluginManager.apply("io.gitlab.arturbosch.detekt")
            pluginManager.apply("org.jetbrains.kotlinx.kover")

            val rootDir = isolated.rootProject.projectDirectory

            extensions.configure<KtlintExtension> {
                version.set(libs.version("ktlint"))
                android.set(true)
                outputToConsole.set(true)
                ignoreFailures.set(false)
                filter {
                    exclude { it.file.path.contains("${java.io.File.separator}build${java.io.File.separator}") }
                }
            }

            extensions.configure<DetektExtension> {
                buildUponDefaultConfig = true
                parallel = true
                config.setFrom(rootDir.file("config/detekt/detekt.yml"))
                source.setFrom(
                    "src/main/kotlin",
                    "src/main/java",
                    "src/test/kotlin",
                    "src/androidTest/kotlin",
                    "src/debug/kotlin",
                )
            }
            tasks.withType<Detekt>().configureEach {
                jvmTarget = "17"
                reports {
                    xml.required.set(true)
                    sarif.required.set(true)
                    html.required.set(true)
                }
            }
            // detekt 1.23.x embeds Kotlin 2.0; keep its own classpath on that version (ADR-013).
            configurations.matching { it.name == "detekt" }.configureEach {
                resolutionStrategy.eachDependency {
                    if (requested.group == "org.jetbrains.kotlin") useVersion(libs.version("detektKotlin"))
                }
            }
            dependencies { add("detektPlugins", libs.library("detekt-formatting")) }

            extensions.configure<KoverProjectExtension> {
                reports {
                    filters {
                        excludes {
                            classes(
                                "*Hilt_*",
                                "*_Factory",
                                "*_Factory\$*",
                                "*_MembersInjector",
                                "*_HiltModules*",
                                "*_Provide*Factory*",
                                "dagger.hilt.internal.aggregatedroot.codegen.*",
                                "hilt_aggregated_deps.*",
                                "*.BuildConfig",
                                "*ComposableSingletons*",
                                "*.R",
                                "*.R\$*",
                            )
                            annotatedBy(
                                "androidx.compose.ui.tooling.preview.Preview",
                                "dagger.Module",
                                "javax.annotation.processing.Generated",
                            )
                        }
                    }
                }
            }

            // Skeleton modules have no tests yet; coverage gates (Kover) catch untested code instead.
            tasks.withType<org.gradle.api.tasks.testing.Test>().configureEach {
                failOnNoDiscoveredTests.set(false)
                // A hung test (a never-idle coroutine loop, a Robolectric deadlock) once ran for two hours.
                // Now a single JUnit 5 test fails after 2 minutes, and a module's whole test task after 10.
                systemProperty("junit.jupiter.execution.timeout.default", TEST_TIMEOUT)
                timeout.set(java.time.Duration.ofMinutes(TEST_TASK_TIMEOUT_MINUTES))
            }

            registerModuleGraphCheck()
        }
    }

    private fun Project.registerModuleGraphCheck() {
        val projectPathValue = path
        val edgesProvider =
            provider {
                configurations
                    .flatMap { configuration ->
                        configuration.dependencies
                            .withType(ProjectDependency::class.java)
                            .map { "${configuration.name}|${it.path}" }
                    }.distinct()
                    .sorted()
            }
        val checkTask =
            tasks.register<CheckModuleGraphTask>("checkModuleGraph") {
                group = "verification"
                description = "Verifies this module only depends on modules allowed by ARCHITECTURE.md."
                projectPath.set(projectPathValue)
                edges.set(edgesProvider)
                reportFile.set(layout.buildDirectory.file("reports/module-graph/result.txt"))
            }
        pluginManager.withPlugin("base") {
            tasks.named("check").configure { dependsOn(checkTask) }
        }
    }
}

private const val TEST_TIMEOUT = "2 m"
private const val TEST_TASK_TIMEOUT_MINUTES = 10L
