plugins {
    alias(libs.plugins.kotlin.jvm)
}

kotlin {
    jvmToolchain(17)
}

dependencies {
    implementation(platform(libs.spring.boot.dependencies))

    api(libs.keel.contract.api)
    api(libs.jackson.databind)
    compileOnly(libs.keel.analysis.metadata)
}
