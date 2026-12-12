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
    implementation(libs.spring.context)
}
