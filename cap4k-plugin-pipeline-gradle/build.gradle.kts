import org.gradle.api.tasks.testing.Test
import org.gradle.jvm.tasks.Jar
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import java.time.Duration

plugins {
    id("buildsrc.convention.kotlin-jvm")
    `java-gradle-plugin`
}

dependencies {
    implementation(gradleApi())
    implementation(gradleKotlinDsl())
    implementation(project(":cap4k-plugin-pipeline-api"))
    implementation(project(":cap4k-plugin-pipeline-agent"))
    implementation(project(":cap4k-plugin-pipeline-core"))
    implementation(project(":cap4k-plugin-pipeline-generator-aggregate"))
    implementation(project(":cap4k-plugin-pipeline-generator-drawing-board"))
    implementation(project(":cap4k-plugin-pipeline-generator-flow"))
    implementation(project(":cap4k-plugin-pipeline-renderer-api"))
    implementation(project(":cap4k-plugin-pipeline-renderer-pebble"))
    implementation(project(":cap4k-plugin-pipeline-source-db"))
    implementation(project(":cap4k-plugin-pipeline-source-design-json"))
    implementation(project(":cap4k-plugin-pipeline-source-enum-manifest"))
    implementation(project(":cap4k-plugin-pipeline-source-value-object-manifest"))
    implementation(project(":cap4k-plugin-pipeline-source-ir-analysis"))
    implementation(project(":cap4k-plugin-pipeline-generator-design"))
    implementation(project(":cap4k-plugin-pipeline-generator-types"))
    implementation(project(":cap4k-plugin-pipeline-json"))
    implementation(libs.h2)

    testImplementation(gradleTestKit())
    testImplementation(platform(libs.junit.bom))
    testImplementation(project(":cap4k-analysis-metadata"))
    testImplementation(project(":cap4k-plugin-code-analysis-compiler"))
    testImplementation(project(":cap4k-plugin-code-analysis-core"))
    testImplementation(project(":ddd-core"))
    testImplementation(project(":ddd-domain-repo-jpa"))
    testImplementation("org.junit.jupiter:junit-jupiter-api")
    testImplementation(libs.kotlin.compile.testing)
    testImplementation("org.jetbrains.kotlin:kotlin-compiler-embeddable:2.2.20")
    testImplementation("org.jetbrains.kotlin:kotlin-annotation-processing-embeddable:2.2.20")
    testImplementation(libs.spring.context)
    testImplementation(libs.jpa)
    testImplementation(libs.jackson.module.kotlin)
    testImplementation(libs.postgresql)
    testRuntimeOnly("org.junit.jupiter:junit-jupiter-engine")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

gradlePlugin {
    plugins {
        create("cap4kPipeline") {
            id = "io.github.ldmoxeii.cap4k.pipeline"
            implementationClass = "com.only4.cap4k.plugin.pipeline.gradle.PipelinePlugin"
            displayName = "Cap4k Pipeline Plugin"
            description = "Runs the minimal Cap4k pipeline vertical slice."
        }
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

tasks.withType<Test>().configureEach {
    timeout.set(Duration.ofMinutes(60))
}

val functionalRepoDir = rootProject.layout.buildDirectory.dir("functional-repo")

tasks.named<Test>("test") {
    // Functional fixtures resolve cap4k runtime modules from build/functional-repo,
    // so the published repository is a real input of the test task.
    dependsOn(rootProject.tasks.named("prepareFunctionalRepo"))
    // Most fixtures run nested Gradle builds; a few forks use the machine without
    // starving the nested daemons on smaller hosts.
    maxParallelForks = (Runtime.getRuntime().availableProcessors() / 3).coerceIn(2, 4)
    // maven-metadata.xml carries publish timestamps; it is not part of what tests read.
    inputs.files(
        fileTree(functionalRepoDir.get().asFile) {
            exclude("**/maven-metadata.xml", "**/maven-metadata.xml.*")
        }
    )
    inputs.property("testPostgresUrl", providers.environmentVariable("CAP4K_TEST_POSTGRES_URL").orElse(""))
    inputs.property("testPostgresUser", providers.environmentVariable("CAP4K_TEST_POSTGRES_USER").orElse(""))
    inputs.property("testPostgresPassword", providers.environmentVariable("CAP4K_TEST_POSTGRES_PASSWORD").orElse(""))
}

tasks.named<Jar>("jar") {
    manifest.attributes["Implementation-Version"] = project.version.toString()
}
val capabilityContractFactsOutput = providers.gradleProperty("capabilityContractFactsOutput")
    .map { project.file(it) }
    .orElse(rootProject.layout.buildDirectory.file("cap4k/capability-contract-facts.json").map { it.asFile })
    .get()

tasks.register<JavaExec>("exportCapabilityContractFacts") {
    group = "verification"
    description = "Exports code-derived Cap4k capability contract facts for repository validation."
    classpath = sourceSets.main.get().runtimeClasspath
    mainClass.set("com.only4.cap4k.plugin.pipeline.gradle.CapabilityContractFactsExporter")
    outputs.file(capabilityContractFactsOutput)
    args(capabilityContractFactsOutput.absolutePath)
}
