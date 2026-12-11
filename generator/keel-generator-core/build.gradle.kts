import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("buildsrc.convention.kotlin-jvm")
    id("java-test-fixtures")
}

dependencies {
    api(project(":generator:keel-generator-api"))
    implementation(project(":generator:keel-generator-json"))
    implementation(project(":generator:keel-generator-agent"))
    implementation(project(":generator:keel-generator-config"))
    implementation(project(":generator:keel-generator-renderer-api"))
    implementation(project(":generator:keel-generator-renderer-pebble"))
    implementation(project(":generator:plan:keel-generator-plan-common"))
    implementation(project(":generator:plan:keel-generator-plan-design"))
    implementation(project(":generator:plan:keel-generator-plan-types"))
    implementation(project(":generator:plan:keel-generator-plan-aggregate"))
    implementation(project(":generator:diagram:keel-generator-diagram"))
    implementation(project(":generator:source:keel-generator-source-model"))
    implementation(project(":generator:source:keel-generator-source-ir-analysis"))
    implementation(project(":model:keel-model-loader"))
    implementation(libs.jackson.dataformat.yaml)

    testImplementation(platform(libs.junit.bom))
    testImplementation("org.junit.jupiter:junit-jupiter-api")
    testRuntimeOnly("org.junit.jupiter:junit-jupiter-engine")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}
