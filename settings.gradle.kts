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

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "OpenTune"

// Pure Kotlin/JVM modules: no Android dependency, unit-testable on any JVM.
include(":pitch-detection")
include(":tuner")
include(":instruments")
include(":metronome")
include(":settings")

// Android library modules.
include(":audio")
include(":data")

// Application: Compose UI, ViewModels, navigation.
include(":app")
