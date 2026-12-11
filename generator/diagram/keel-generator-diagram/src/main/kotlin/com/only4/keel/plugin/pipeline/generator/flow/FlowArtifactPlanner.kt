package com.only4.keel.plugin.pipeline.generator.flow

import com.only4.keel.plugin.pipeline.api.*

class FlowArtifactPlanner : GeneratorProvider {
    override val id: String = "flow"
    override val descriptor: PipelineCapabilityDescriptor = PipelineCapabilityDescriptor.builtIn(
        providerId = id,
        displayName = "Flow Generator",
        kind = PipelineCapabilityKind.GENERATOR,
        module = "keel-generator-diagram",
        activation = PipelineCapabilityActivation.EXPLICIT_CONFIGURATION,
        tacticalCarriers = listOf(
            "Input: Raw Analysis Graph Evidence",
            "Entry-centered Causal Flow Evidence",
            "Trigger Families: Actor, Event, Time",
            "Current Actor Detectors: Spring HTTP Controller Method, Typed Endpoint MVC Binding, Typed Endpoint RPC Provider Binding",
            "Endpoint HTTP Binding: Command Root, Query Graph-only",
            "Endpoint RPC Provider Binding: Command Root, Query Graph-only; Consumer Proxy Excluded",
            "Current Event Detector: Inbound Integration Event",
            "Current Time Detector: Spring @Scheduled Method",
            "Visible: Concrete Trigger, Command, Domain Event, Integration Event",
            "Folded: Command Handler, Domain Event Handler, Integration Event Handler, Entity Method",
            "Projection: Equivalence Classes, Detail Drilldown, Root After Projection, Cycle Preservation",
            "Output: Deterministic Flow JSON, Archify Architecture Candidates, Index With Skipped Entries",
        ),
        executionLanes = listOf(PipelineExecutionLane.ANALYSIS),
        tasks = listOf(PipelinePublicTasks.ANALYSIS_PLAN, PipelinePublicTasks.ANALYSIS_GENERATE),
        inputRequirements = listOf(
            PipelineInputRequirement(
                id = "flow-analysis",
                capabilityIds = listOf("pipeline.source.ir-analysis"),
            ),
        ),
        outputKinds = listOf(ArtifactOutputKind.OUTPUT_ARTIFACT),
        boundaries = listOf(
            PipelineCapabilityBoundary(PipelineBoundaryKind.GENERATION, PipelineBoundaryAuthorities.PIPELINE_GENERATOR),
            PipelineCapabilityBoundary(PipelineBoundaryKind.ANALYZER, PipelineBoundaryAuthorities.ANALYZER_OBSERVATION),
        ),
    )

    override fun plan(config: ProjectConfig, model: CanonicalModel): List<ArtifactPlanItem> {
        val graph = model.analysisGraph ?: return listOf(indexPlanItem(skippedOnlyIndexJson()))
        val artifactLayout = ArtifactLayoutResolver(config.basePackage, config.artifactLayout)
        val outputRoot = ArtifactLayoutResolver.FLOW_OUTPUT_ROOT
        val plannedFlows = buildPlannedFlows(graph)

        val entryArtifacts = plannedFlows.entries.flatMap { flow ->
            listOf(
                artifact(
                    artifactLayout = artifactLayout,
                    outputRoot = outputRoot,
                    templateId = "flow/entry.json.peb",
                    outputPath = "${flow.slug}.json",
                    content = flow.jsonContent,
                ),
                artifact(
                    artifactLayout = artifactLayout,
                    outputRoot = outputRoot,
                    templateId = "flow/entry.architecture.json.peb",
                    outputPath = "${flow.slug}.architecture.json",
                    content = flow.architectureJsonContent,
                ),
            ) + flow.details.flatMap { detail ->
                listOf(
                    artifact(
                        artifactLayout = artifactLayout,
                        outputRoot = outputRoot,
                        templateId = "flow/detail.json.peb",
                        outputPath = "detail/${detail.id}.json",
                        content = detail.jsonContent,
                    ),
                    artifact(
                        artifactLayout = artifactLayout,
                        outputRoot = outputRoot,
                        templateId = "flow/detail.architecture.json.peb",
                        outputPath = "detail/${detail.id}.architecture.json",
                        content = detail.architectureJsonContent,
                    ),
                )
            }
        }

        return entryArtifacts + indexPlanItem(plannedFlows.indexJsonContent)
    }

    private fun artifact(
        artifactLayout: ArtifactLayoutResolver,
        outputRoot: String,
        templateId: String,
        outputPath: String,
        content: String,
    ): ArtifactPlanItem = ArtifactPlanItem(
        generatorId = id,
        moduleRole = "project",
        templateId = templateId,
        outputPath = artifactLayout.projectResourcePath(outputRoot, outputPath),
        context = mapOf("jsonContent" to content),
        conflictPolicy = ConflictPolicy.OVERWRITE,
        outputKind = ArtifactOutputKind.OUTPUT_ARTIFACT,
        resolvedOutputRoot = outputRoot,
    )

    private fun indexPlanItem(indexJsonContent: String): ArtifactPlanItem = ArtifactPlanItem(
        generatorId = id,
        moduleRole = "project",
        templateId = "flow/index.json.peb",
        outputPath = ArtifactLayoutResolver.joinPath(ArtifactLayoutResolver.FLOW_OUTPUT_ROOT, "index.json"),
        context = mapOf("jsonContent" to indexJsonContent),
        conflictPolicy = ConflictPolicy.OVERWRITE,
        outputKind = ArtifactOutputKind.OUTPUT_ARTIFACT,
        resolvedOutputRoot = ArtifactLayoutResolver.FLOW_OUTPUT_ROOT,
    )

    private fun skippedOnlyIndexJson(): String = renderFlowIndexJson(
        FlowIndexPayload(
            flows = emptyList(),
            skipped = listOf(FlowSkippedEntryPayload(reason = "no-analysis-graph")),
        ),
    )

}
