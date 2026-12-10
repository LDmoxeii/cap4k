package com.only4.keel.plugin.pipeline.gradle

import com.only4.keel.plugin.pipeline.api.PlanOutcome
import com.only4.keel.plugin.pipeline.api.PlanReport
import com.only4.keel.plugin.pipeline.api.PipelineDiagnosticsException
import com.only4.keel.plugin.pipeline.json.PipelineJson
import org.gradle.api.DefaultTask
import org.gradle.api.file.FileCollection
import org.gradle.api.tasks.Classpath
import org.gradle.api.tasks.TaskAction
import org.gradle.work.DisableCachingByDefault

@DisableCachingByDefault(because = "Produces a diagnostic plan from project configuration and undeclared analysis inputs")
abstract class KeelAnalysisPlanTask : DefaultTask() {
    @get:Classpath
    val pipelineExtensionClasspath: FileCollection
        get() = pipelineExtensionClasspath(project)

    @TaskAction
    fun runPlan() {
        val config = analysisTaskConfig(keelProjectConfig(project))
        val outputFile = project.layout.buildDirectory.file("keel/analysis-plan.json").get().asFile
        outputFile.parentFile.mkdirs()
        try {
            val result = buildAnalysisRunner(project, config, exportEnabled = false).run(config)
            writePlanReport(
                outputFile = outputFile,
                report = PlanReport(
                    items = result.planItems,
                    outcome = PlanOutcome.SUCCEEDED,
                    diagnostics = result.diagnostics,
                    managedFieldDefaults = null,
                    managedFieldPolicies = emptyList(),
                    evidence = planEvidence(project, config),
                )
            )
        } catch (error: PipelineDiagnosticsException) {
            writePlanReport(
                outputFile = outputFile,
                report = PlanReport(
                    items = emptyList(),
                    outcome = PlanOutcome.FAILED,
                    diagnostics = error.diagnostics,
                    managedFieldDefaults = null,
                    managedFieldPolicies = emptyList(),
                    evidence = planEvidence(project, config),
                )
            )
            throw error
        }
    }

    private fun writePlanReport(outputFile: java.io.File, report: PlanReport) {
        val mapper = PipelineJson.newMapper(includeNulls = true)
        outputFile.writeText(PipelineJson.prettyWriter(mapper).writeValueAsString(report))
    }
}
