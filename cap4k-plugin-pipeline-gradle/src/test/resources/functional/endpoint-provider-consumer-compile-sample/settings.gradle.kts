pluginManagement { repositories { gradlePluginPortal(); mavenCentral() } }
dependencyResolutionManagement { repositories {
        maven { url = uri("__CAP4K_FUNCTIONAL_REPO__") }
 mavenCentral() } }
rootProject.name = "endpoint-provider-consumer-compile-sample"
include("contract", "provider", "consumer")
