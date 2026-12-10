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
rootProject.name = "design-domain-event-compile-sample"
include("demo-domain", "demo-application")
