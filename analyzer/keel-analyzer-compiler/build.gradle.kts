plugins {
    id("buildsrc.convention.kotlin-jvm")
}

dependencies {
    implementation(project(":analyzer:keel-analyzer-core"))
    compileOnly("org.jetbrains.kotlin:kotlin-compiler-embeddable:2.2.20")

    testImplementation(platform(libs.junit.bom))
    testImplementation(project(":generator:keel-generator-api"))
    testImplementation(project(":generator:keel-generator-renderer-api"))
    testImplementation(project(":generator:keel-generator-renderer-pebble"))
    testImplementation(project(":generator:source:keel-generator-source-ir-analysis"))
    testImplementation(libs.jackson.module.kotlin)
    testImplementation("org.junit.jupiter:junit-jupiter-api")
    testRuntimeOnly("org.junit.jupiter:junit-jupiter-engine")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
    testImplementation(libs.kotlin.compile.testing)
    testImplementation("org.jetbrains.kotlin:kotlin-compiler-embeddable:2.2.20")
    testImplementation("org.jetbrains.kotlin:kotlin-annotation-processing-embeddable:2.2.20")
}

val compilerJar = tasks.jar.flatMap { it.archiveFile }
tasks.test {
    inputs.file(compilerJar)
    systemProperty("keel.test.compiler.jar", compilerJar.get().asFile.absolutePath)
}
