import com.android.build.api.dsl.LibraryExtension
import com.nakibul.hassan.reelsblocker.buildlogic.addAndroidUnitTestDependencies
import com.nakibul.hassan.reelsblocker.buildlogic.configureJava
import com.nakibul.hassan.reelsblocker.buildlogic.configureKotlinCompiler
import com.nakibul.hassan.reelsblocker.buildlogic.configureReelsLint
import com.nakibul.hassan.reelsblocker.buildlogic.libs
import com.nakibul.hassan.reelsblocker.buildlogic.version
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.kotlin.dsl.configure

/** Android library defaults. Namespace is derived from the project path. Robolectric unit tests (ADR-005). */
class AndroidLibraryConventionPlugin : Plugin<Project> {
    override fun apply(target: Project) {
        with(target) {
            pluginManager.apply("com.android.library")
            pluginManager.apply("reels.quality")

            extensions.configure<LibraryExtension> {
                namespace = "com.nakibul.hassan.reelsblocker" + path.replace(':', '.').replace('-', '_')
                compileSdk = libs.version("compileSdk").toInt()
                compileSdkMinor = libs.version("compileSdkMinor").toInt()
                defaultConfig {
                    minSdk = libs.version("minSdk").toInt()
                    testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
                    if (file("consumer-rules.pro").exists()) consumerProguardFiles("consumer-rules.pro")
                }
                compileOptions.configureJava()
                lint {
                    configureReelsLint()
                    targetSdk = libs.version("targetSdk").toInt()
                }
                testOptions {
                    targetSdk = libs.version("targetSdk").toInt()
                    unitTests.isIncludeAndroidResources = true
                    animationsDisabled = true
                }
            }
            configureKotlinCompiler()
            addAndroidUnitTestDependencies()
        }
    }
}
