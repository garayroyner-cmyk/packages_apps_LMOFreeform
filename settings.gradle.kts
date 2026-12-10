//enable projects.x for implementation
enableFeaturePreview("TYPESAFE_PROJECT_ACCESSORS")

pluginManagement {
    includeBuild("ZygoteLoader") {
        dependencySubstitution {
            substitute(module("com.github.kr328.gradle.zygote:runtime")).using(project(":runtime"))
        }
    }
    repositories {
        gradlePluginPortal()
        google()
        mavenCentral()
    }
}

includeBuild("MagicLibrary") {
    dependencySubstitution {
        substitute(module("com.github.kr328.magic:library")).using(project(":library"))
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "Mi-Freeform"
include(
    ":app",
    ":freeform-server",
    ":service"
)
