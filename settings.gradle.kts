pluginManagement {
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
plugins {
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "arch"
include(
    ":app",
    ":core:model",
    ":core:domain",
    ":core:testing",
    ":core:data",
    ":core:database",
    ":core:network",
    ":core:designsystem",
    ":core:ui",
    ":feature:feed",
    ":feature:post",
    ":feature:profile",
    ":feature:search",
    ":feature:graph",
    ":feature:notifications",
)
