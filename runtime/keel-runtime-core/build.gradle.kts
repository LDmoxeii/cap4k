plugins {
    id("buildsrc.convention.kotlin-jvm")
}

dependencies {
    // Platform dependencies for BOM management
    api(platform(libs.spring.boot.dependencies))

    // Core API dependencies that are exposed to consumers
    api(libs.validation)
    api(project(":contract:keel-contract-api"))

    // Compile-only dependencies - Spring framework
    compileOnly(libs.spring.context)
    compileOnly(libs.spring.tx)
    compileOnly(libs.spring.messaging)

    // Common dependencies
    implementation(libs.slf4j)
    api(libs.jackson.module.kotlin)
    implementation(libs.jackson.datatype.jsr310)

    // Test dependencies
    testImplementation(platform(libs.junit.bom))
    testImplementation(libs.mockk) {
        exclude(group = "org.slf4j", module = "slf4j-api")
    }
    testImplementation("org.junit.jupiter:junit-jupiter-api")
    testImplementation("org.junit.jupiter:junit-jupiter-params")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
    testRuntimeOnly("org.junit.jupiter:junit-jupiter-engine")

    testImplementation(libs.spring.context)
    testImplementation(libs.spring.tx)
    testImplementation(libs.spring.messaging)
    testImplementation(libs.jpa)
}
