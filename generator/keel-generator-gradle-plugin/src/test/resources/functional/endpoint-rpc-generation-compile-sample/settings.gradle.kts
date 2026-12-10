pluginManagement { repositories { gradlePluginPortal(); mavenCentral() } }
dependencyResolutionManagement { repositories {
        maven { url = uri("__CAP4K_FUNCTIONAL_REPO__") }
 mavenCentral() } }
rootProject.name = "endpoint-rpc-generation-compile-sample"
include("contract", "provider-adapter", "provider-start", "endpoint-client", "consumer", "consumer-start")

