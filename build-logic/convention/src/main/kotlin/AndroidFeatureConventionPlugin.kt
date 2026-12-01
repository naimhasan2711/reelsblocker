import com.nakibul.hassan.reelsblocker.buildlogic.library
import com.nakibul.hassan.reelsblocker.buildlogic.libs
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.kotlin.dsl.dependencies
import org.gradle.kotlin.dsl.project

/**
 * Feature module = Android library + Compose + Hilt + type-safe navigation.
 * Features may only see core:domain, core:ui, core:designsystem and core:model (enforced by checkModuleGraph).
 */
class AndroidFeatureConventionPlugin : Plugin<Project> {
    override fun apply(target: Project) {
        with(target) {
            pluginManager.apply("reels.android.library")
            pluginManager.apply("reels.android.compose")
            pluginManager.apply("reels.android.hilt")
            pluginManager.apply("org.jetbrains.kotlin.plugin.serialization")

            dependencies {
                add("implementation", project(":core:ui"))
                add("implementation", project(":core:designsystem"))
                add("implementation", project(":core:domain"))
                add("implementation", project(":core:model"))

                add("implementation", libs.library("androidx-hilt-navigation-compose"))
                add("implementation", libs.library("androidx-lifecycle-runtime-compose"))
                add("implementation", libs.library("androidx-lifecycle-viewmodel-compose"))
                add("implementation", libs.library("androidx-navigation-compose"))
                add("implementation", libs.library("kotlinx-serialization-json"))
                add("implementation", libs.library("androidx-compose-material3"))
                add("testImplementation", project(":core:testing"))
            }
        }
    }
}
