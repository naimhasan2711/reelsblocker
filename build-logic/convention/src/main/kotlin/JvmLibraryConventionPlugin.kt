import com.nakibul.hassan.reelsblocker.buildlogic.JAVA_VERSION
import com.nakibul.hassan.reelsblocker.buildlogic.configureKotlinCompiler
import com.nakibul.hassan.reelsblocker.buildlogic.library
import com.nakibul.hassan.reelsblocker.buildlogic.libs
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.api.plugins.JavaPluginExtension
import org.gradle.api.tasks.testing.Test
import org.gradle.kotlin.dsl.configure
import org.gradle.kotlin.dsl.dependencies
import org.gradle.kotlin.dsl.withType

/** Pure Kotlin/JVM module: no Android APIs can resolve here (ARCHITECTURE §2.1). JUnit 5 (ADR-005). */
class JvmLibraryConventionPlugin : Plugin<Project> {
    override fun apply(target: Project) {
        with(target) {
            pluginManager.apply("org.jetbrains.kotlin.jvm")
            pluginManager.apply("reels.quality")

            extensions.configure<JavaPluginExtension> {
                sourceCompatibility = JAVA_VERSION
                targetCompatibility = JAVA_VERSION
            }
            configureKotlinCompiler()

            tasks.withType<Test>().configureEach {
                useJUnitPlatform()
                failOnNoDiscoveredTests.set(false)
            }

            dependencies {
                add("testImplementation", platform(libs.library("junit5-bom")))
                add("testImplementation", libs.library("junit5-jupiter"))
                add("testImplementation", libs.library("junit5-params"))
                add("testRuntimeOnly", libs.library("junit5-launcher"))
                add("testImplementation", libs.library("mockk"))
                add("testImplementation", libs.library("turbine"))
                add("testImplementation", libs.library("kotlinx-coroutines-test"))
            }
        }
    }
}
