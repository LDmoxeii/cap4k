package com.only4.keel.plugin.pipeline.gradle

import com.only4.keel.plugin.pipeline.api.ProjectConfig
import org.gradle.api.DefaultTask
import org.gradle.api.file.FileCollection
import org.gradle.api.tasks.Classpath
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.InputFiles
import org.gradle.api.tasks.Internal
import org.gradle.api.tasks.LocalState
import org.gradle.api.tasks.OutputDirectories
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction
import org.gradle.work.DisableCachingByDefault
import java.io.File

@DisableCachingByDefault(because = "Uses local managed-root history to clean stale generated outputs safely")
abstract class KeelGenerateSourcesTask : DefaultTask() {
    private var cachedConfig: ProjectConfig? = null

    init {
        outputs.upToDateWhen {
            !hasUntrackedLiveDbInput
        }
    }

    private fun currentConfig(): ProjectConfig =
        cachedConfig ?: generatedSourceTaskConfig(keelProjectConfig(project)).also { cachedConfig = it }

    @get:Input
    val inputSnapshot: String
        get() = generatedSourceTaskInputSnapshot(
            rootProject = project.rootProject,
            config = currentConfig(),
        )

    @get:InputFiles
    @get:PathSensitive(PathSensitivity.RELATIVE)
    val inputFiles: FileCollection
        get() = generatedSourceTaskInputFiles(
            project = project,
            config = currentConfig(),
        )

    @get:Classpath
    val pipelineExtensionClasspath: FileCollection
        get() = pipelineExtensionClasspath(project)

    @get:OutputDirectories
    val outputDirectories: FileCollection
        get() = project.files(
            generatedSourceManagedOutputDirectories(
                rootProject = project.rootProject,
                config = currentConfig(),
            )
        )

    @get:LocalState
    val managedRootsState: File
        get() = generatedSourceManagedRootsStateFile(project.rootProject)

    @get:Internal
    val hasUntrackedLiveDbInput: Boolean
        get() = generatedSourceTaskHasUntrackedLiveDbInput(
            project = project,
            config = currentConfig(),
        )

    @TaskAction
    fun generateSources() {
        val config = currentConfig()
        cleanGeneratedSourceOutputDirectories(project.rootProject, config)
        buildGeneratedSourceRunner(project, config).run(config)
        ensureGeneratedSourceOutputDirectories(project.rootProject, config)
        recordManagedGeneratedSourceOutputDirectories(project.rootProject, config)
    }
}
