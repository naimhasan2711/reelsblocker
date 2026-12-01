import com.android.build.api.dsl.ApplicationExtension
import com.nakibul.hassan.reelsblocker.buildlogic.addAndroidUnitTestDependencies
import com.nakibul.hassan.reelsblocker.buildlogic.configureJava
import com.nakibul.hassan.reelsblocker.buildlogic.configureKotlinCompiler
import com.nakibul.hassan.reelsblocker.buildlogic.configureReelsLint
import com.nakibul.hassan.reelsblocker.buildlogic.libs
import com.nakibul.hassan.reelsblocker.buildlogic.version
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.kotlin.dsl.configure

/** Application defaults: SDK levels, R8 full mode + resource shrinking in release, strict lint. */
class AndroidApplicationConventionPlugin : Plugin<Project> {
    override fun apply(target: Project) {
        with(target) {
            pluginManager.apply("com.android.application")
            pluginManager.apply("reels.quality")

            extensions.configure<ApplicationExtension> {
                compileSdk = libs.version("compileSdk").toInt()
                compileSdkMinor = libs.version("compileSdkMinor").toInt()
                defaultConfig {
                    minSdk = libs.version("minSdk").toInt()
                    targetSdk = libs.version("targetSdk").toInt()
                    testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
                    vectorDrawables.useSupportLibrary = true
                }
                compileOptions.configureJava()
                buildFeatures {
                    buildConfig = true
                }
                lint {
                    configureReelsLint()
                    checkDependencies = true
                }
                testOptions {
                    unitTests.isIncludeAndroidResources = true
                    animationsDisabled = true
                }
                packaging {
                    resources.excludes +=
                        setOf(
                            "/META-INF/{AL2.0,LGPL2.1}",
                            "/META-INF/LICENSE*",
                            "/META-INF/NOTICE*",
                            "/META-INF/*.kotlin_module",
                            "DebugProbesKt.bin",
                        )
                }
                buildTypes {
                    getByName("release") {
                        isMinifyEnabled = true
                        isShrinkResources = true
                        isDebuggable = false
                        proguardFiles(
                            getDefaultProguardFile("proguard-android-optimize.txt"),
                            "proguard-rules.pro",
                        )
                    }
                }
            }
            configureKotlinCompiler()
            addAndroidUnitTestDependencies()
        }
    }
}
