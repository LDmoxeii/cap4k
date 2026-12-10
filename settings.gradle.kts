// The settings file is the entry point of every Gradle build.
// Its primary purpose is to define the subprojects.
// It is also used for some aspects of project-wide configuration, like managing plugins, dependencies, etc.
// https://docs.gradle.org/current/userguide/settings_file_basics.html

dependencyResolutionManagement {
    // Use Maven Central as the default repository (where Gradle will download dependencies) in all subprojects.
    @Suppress("UnstableApiUsage")
    repositories {
        mavenCentral()
    }
}

plugins {
    // Use the Foojay Toolchains plugin to automatically download JDKs required by subprojects.
    id("org.gradle.toolchains.foojay-resolver-convention") version "0.8.0"
}

include(
    "runtime:keel-runtime-core",
    "runtime:keel-runtime-endpoint-http",
    "runtime:keel-runtime-endpoint-rpc",
    "runtime:keel-runtime-endpoint-rpc-http",
    "runtime:keel-runtime-application-command-jpa",
    "runtime:keel-runtime-domain-event-jpa",
    "runtime:keel-runtime-domain-repo-jpa",
    "runtime:keel-runtime-integration-event-http",
    "runtime:keel-runtime-integration-event-rabbitmq",
    "runtime:keel-runtime-integration-event-rocketmq",
)
include(
    "runtime:starters:keel-runtime-core-starter",
    "runtime:starters:keel-runtime-endpoint-http-starter",
    "runtime:starters:keel-runtime-endpoint-rpc-http-starter",
    "runtime:starters:keel-runtime-jpa-starter",
    "runtime:starters:keel-runtime-command-jpa-starter",
    "runtime:starters:keel-runtime-domain-event-jpa-starter",
    "runtime:starters:keel-runtime-integration-event-http-starter",
    "runtime:starters:keel-runtime-integration-event-rabbitmq-starter",
    "runtime:starters:keel-runtime-integration-event-rocketmq-starter",
)
include("contract:keel-contract-api")
include(
    "model:keel-model-schema",
    "model:keel-model-loader",
    "model:keel-model-view",
)
include(
    "generator:keel-generator-config",
    "generator:keel-generator-cli",
)
include(
    "analyzer:keel-analyzer-metadata",
    "analyzer:keel-analyzer-core",
    "analyzer:keel-analyzer-compiler",
)
include(
    "generator:keel-generator-api",
    "generator:keel-generator-core",
    "generator:keel-generator-json",
    "generator:keel-generator-agent",
    "generator:keel-generator-renderer-api",
    "generator:keel-generator-renderer-pebble",
    "generator:keel-generator-gradle-plugin",
)
include(
    "generator:source:keel-generator-source-design-json",
    "generator:source:keel-generator-source-db",
    "generator:source:keel-generator-source-enum-manifest",
    "generator:source:keel-generator-source-value-object-manifest",
    "generator:source:keel-generator-source-ir-analysis",
)
include(
    "generator:plan:keel-generator-plan-common",
    "generator:plan:keel-generator-plan-design",
    "generator:plan:keel-generator-plan-types",
    "generator:plan:keel-generator-plan-aggregate",
)
include(
    "generator:diagram:keel-generator-diagram",
    "generator:diagram:keel-generator-drawing-board",
)

rootProject.name = "keel"
