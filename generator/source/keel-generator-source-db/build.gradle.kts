plugins {
    id("buildsrc.convention.kotlin-jvm")
}

dependencies {
    implementation(project(":generator:keel-generator-api"))

    testImplementation(platform(libs.junit.bom))
    testImplementation(libs.h2)
    testImplementation("org.junit.jupiter:junit-jupiter-api")
    testRuntimeOnly("org.junit.jupiter:junit-jupiter-engine")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}
