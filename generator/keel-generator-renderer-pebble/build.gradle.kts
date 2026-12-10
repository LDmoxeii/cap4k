import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("buildsrc.convention.kotlin-jvm")
}

dependencies {
    implementation(project(":generator:keel-generator-api"))
    implementation(project(":generator:keel-generator-renderer-api"))
    implementation(project(":generator:keel-generator-json"))
    implementation(libs.pebble)

    testImplementation(platform(libs.junit.bom))
    testImplementation(project(":runtime:keel-runtime-core"))
    testImplementation("org.junit.jupiter:junit-jupiter-api")
    testImplementation(libs.kotlin.compile.testing)
    testImplementation("org.jetbrains.kotlin:kotlin-compiler-embeddable:2.2.20")
    testRuntimeOnly("org.junit.jupiter:junit-jupiter-engine")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}
