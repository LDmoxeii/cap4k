plugins {
    id("buildsrc.convention.kotlin-jvm")
}

dependencies {
    api(libs.jackson.module.kotlin)
    implementation(libs.json.schema.validator)

    testImplementation(platform(libs.junit.bom))
    testImplementation("org.junit.jupiter:junit-jupiter-api")
    testRuntimeOnly("org.junit.jupiter:junit-jupiter-engine")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

tasks.test {
    systemProperty("keel.examples.dir", rootProject.file("model/examples").absolutePath)
}
