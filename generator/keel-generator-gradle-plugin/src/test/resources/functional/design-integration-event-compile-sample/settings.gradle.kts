pluginManagement {
    repositories {
        gradlePluginPortal()
        mavenCentral()
    }
}

dependencyResolutionManagement {
    repositories {
        maven { url = uri("__CAP4K_FUNCTIONAL_REPO__") }

        mavenCentral()
    }
}
rootProject.name = "design-integration-event-compile-sample"
include("demo-contract", "demo-application")
