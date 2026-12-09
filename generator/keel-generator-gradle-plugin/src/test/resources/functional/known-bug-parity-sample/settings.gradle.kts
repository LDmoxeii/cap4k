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
rootProject.name = "known-bug-parity-sample"
include("demo-contract", "demo-domain", "demo-application", "demo-adapter")
