pluginManagement {
    repositories {
        gradlePluginPortal()
        mavenCentral()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        mavenCentral()
    }
}

val cap4kLocalPath = providers.gradleProperty("cap4k.local.path")
if (cap4kLocalPath.isPresent) {
    includeBuild(cap4kLocalPath.get())
}

rootProject.name = "endpoint-handler-compile-sample"
include("contract")
include("adapter")
