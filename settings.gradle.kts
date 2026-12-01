pluginManagement {
    includeBuild("build-logic")
    repositories {
        google {
            content {
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("com\\.google.*")
                includeGroupByRegex("androidx.*")
            }
        }
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google {
            content {
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("com\\.google.*")
                includeGroupByRegex("androidx.*")
            }
        }
        mavenCentral()
    }
}

rootProject.name = "ReelsBlocker"

include(":app")

include(":core:common")
include(":core:model")
include(":core:domain")
include(":core:data")
include(":core:datastore")
include(":core:database")
include(":core:network")
include(":core:security")
include(":core:designsystem")
include(":core:ui")
include(":core:testing")

include(":feature:home")
include(":feature:onboarding")
include(":feature:schedule")
include(":feature:allowance")
include(":feature:lock")
include(":feature:stats")
include(":feature:settings")
include(":feature:blocked")

include(":blocker:engine")
include(":blocker:service")
