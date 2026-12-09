plugins {
    kotlin("jvm") version "2.2.20"
}

kotlin {
    jvmToolchain(17)
}

dependencies {
    implementation(project(":demo-contract"))
    implementation(project(":demo-domain"))
    implementation("io.github.ldmoxeii:keel-runtime-core:0.6.0-dev")
    implementation("jakarta.validation:jakarta.validation-api:3.0.2")
    implementation("org.jetbrains.kotlin:kotlin-reflect:2.2.20")
    implementation("org.springframework:spring-context")
}

