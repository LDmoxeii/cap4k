import org.jetbrains.kotlin.gradle.tasks.KotlinCompile

plugins {
    kotlin("jvm")
}

kotlin {
    jvmToolchain(17)
}

val cap4kAnalysisCompiler by configurations.creating

dependencies {
    implementation("io.github.ldmoxeii:keel-contract-api:0.6.0-dev")
    implementation("jakarta.validation:jakarta.validation-api:3.1.1")
    compileOnly("io.github.ldmoxeii:keel-analyzer-metadata:0.6.0-dev")
    cap4kAnalysisCompiler("io.github.ldmoxeii:keel-analyzer-compiler:0.6.0-dev")
}

tasks.named<KotlinCompile>("compileKotlin") {
    compilerOptions.freeCompilerArgs.addAll(providers.provider {
        cap4kAnalysisCompiler.resolve().map { "-Xplugin=${it.absolutePath}" }
    })
}

