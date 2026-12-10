plugins {
    kotlin("jvm") version "2.2.20"
}

kotlin {
    jvmToolchain(17)
}

dependencies {
    implementation(project(":demo-contract"))
    implementation("io.github.ldmoxeii:keel-runtime-core:0.6.0-dev")
    implementation("org.springframework:spring-context")
}
