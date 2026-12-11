package com.only4.keel.plugin.pipeline.gradle

import com.only4.keel.plugin.pipeline.core.regeneration.KeelAcceptEngine
import com.only4.keel.plugin.pipeline.core.regeneration.KeelUpdateEngine
import org.gradle.api.DefaultTask
import org.gradle.api.file.FileCollection
import org.gradle.api.tasks.Classpath
import org.gradle.api.tasks.TaskAction
import org.gradle.work.DisableCachingByDefault
import java.io.PrintStream

/**
 * Gradle 薄壳：与 `keel update` 走同一个引擎，不复制分类、合并或 lock 逻辑。
 */
@DisableCachingByDefault(because = "Merges author-owned files and advances keel.lock")
abstract class KeelUpdateTask : DefaultTask() {
    @get:Classpath
    val pipelineExtensionClasspath: FileCollection
        get() = pipelineExtensionClasspath(project)

    @TaskAction
    fun update() {
        val exit = KeelUpdateEngine(
            projectDir = project.projectDir.toPath().toAbsolutePath().normalize(),
            pluginJars = pipelineExtensionClasspath.files.map { file -> file.toPath() },
            currentVersion = keelGeneratorVersion(),
            dryRun = false,
            verbose = false,
            out = PrintStream(System.out, true, Charsets.UTF_8),
            err = PrintStream(System.err, true, Charsets.UTF_8),
        ).run()
        check(exit == 0) { "keel update failed with exit code $exit" }
    }
}

@DisableCachingByDefault(because = "Advances keel.lock from the current working tree")
abstract class KeelAcceptTask : DefaultTask() {
    @get:Classpath
    val pipelineExtensionClasspath: FileCollection
        get() = pipelineExtensionClasspath(project)

    @TaskAction
    fun accept() {
        val exit = KeelAcceptEngine(
            projectDir = project.projectDir.toPath().toAbsolutePath().normalize(),
            pluginJars = pipelineExtensionClasspath.files.map { file -> file.toPath() },
            currentVersion = keelGeneratorVersion(),
            verbose = false,
            out = PrintStream(System.out, true, Charsets.UTF_8),
            err = PrintStream(System.err, true, Charsets.UTF_8),
        ).run()
        check(exit == 0) { "keel accept failed with exit code $exit" }
    }
}

internal fun keelGeneratorVersion(): String =
    KeelUpdateTask::class.java.`package`.implementationVersion
        ?.takeIf { value -> value.isNotBlank() }
        ?: "development"
