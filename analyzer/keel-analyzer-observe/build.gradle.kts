plugins {
    id("buildsrc.convention.kotlin-jvm")
}

dependencies {
    implementation("io.github.bonede:tree-sitter:0.24.4")
    implementation("io.github.bonede:tree-sitter-kotlin:0.3.8.1")

    testImplementation(platform(libs.junit.bom))
    testImplementation("org.junit.jupiter:junit-jupiter-api")
    testRuntimeOnly("org.junit.jupiter:junit-jupiter-engine")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}
