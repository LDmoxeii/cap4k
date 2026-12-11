plugins {
    alias(libs.plugins.kotlin.jvm)
}

kotlin {
    jvmToolchain(17)
}

dependencies {
    implementation(platform(libs.spring.boot.dependencies))

    implementation(project(":contract"))
    implementation(libs.keel.runtime.core)
    compileOnly(libs.keel.analysis.metadata)
    implementation(libs.spring.context)
}
