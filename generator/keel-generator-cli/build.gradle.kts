import org.gradle.jvm.tasks.Jar
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("buildsrc.convention.kotlin-jvm")
    application
}

dependencies {
    implementation(libs.jackson.dataformat.yaml)
    implementation(project(":analyzer:keel-analyzer-compiler"))
    implementation(project(":analyzer:keel-analyzer-observe"))
    implementation(project(":generator:keel-generator-api"))
    implementation(project(":generator:keel-generator-core"))
    implementation(project(":generator:keel-generator-config"))
    implementation(project(":generator:keel-generator-renderer-api"))
    implementation(project(":generator:keel-generator-renderer-pebble"))
    implementation(project(":model:keel-model-loader"))
    implementation("org.jetbrains.kotlin:kotlin-compiler-embeddable:2.2.20")

    runtimeOnly(libs.slf4j.nop)

    testImplementation(platform(libs.junit.bom))
    testImplementation(testFixtures(project(":generator:keel-generator-core")))
    testImplementation("org.junit.jupiter:junit-jupiter-api")
    testRuntimeOnly("org.junit.jupiter:junit-jupiter-engine")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

tasks.processResources {
    val expectedVersion = project.version.toString()
    filesMatching("keel-cli-build.properties") {
        expand(mapOf("expectedVersion" to expectedVersion))
    }
    from(rootProject.layout.projectDirectory) {
        include("gradlew", "gradlew.bat", "gradle/wrapper/gradle-wrapper.jar", "gradle/wrapper/gradle-wrapper.properties")
        into("archetypes/minimal")
    }
}

application {
    applicationName = "keel"
    mainClass.set("com.only4.keel.cli.MainKt")
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

tasks.named<Jar>("jar") {
    manifest.attributes["Implementation-Version"] = project.version.toString()
}

tasks.named<Test>("test") {
    systemProperty("keel.parity.fixture", rootProject.file("generator/examples/parity").absolutePath)
}
