package com.only4.keel.plugin.pipeline.gradle

import org.gradle.api.DefaultTask
import org.gradle.api.file.FileCollection
import org.gradle.api.tasks.Classpath
import org.gradle.api.tasks.TaskAction
import org.gradle.work.DisableCachingByDefault

@DisableCachingByDefault(because = "Exports analysis artifacts to project-defined paths without declared task outputs")
abstract class KeelAnalysisGenerateTask : DefaultTask() {
    @get:Classpath
    val pipelineExtensionClasspath: FileCollection
        get() = pipelineExtensionClasspath(project)

    @TaskAction
    fun generate() {
        val config = analysisTaskConfig(keelProjectConfig(project))
        buildAnalysisRunner(project, config, exportEnabled = true).run(config)
    }
}
