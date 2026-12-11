package com.only4.keel.plugin.pipeline.generator.flow

import com.fasterxml.jackson.databind.JsonNode
import com.only4.keel.plugin.pipeline.api.AnalysisEdgeModel
import com.only4.keel.plugin.pipeline.api.AnalysisGraphModel
import com.only4.keel.plugin.pipeline.api.AnalysisNodeModel
import com.only4.keel.plugin.pipeline.api.ArtifactPlanItem
import com.only4.keel.plugin.pipeline.api.CanonicalModel
import com.only4.keel.plugin.pipeline.api.ConflictPolicy
import com.only4.keel.plugin.pipeline.api.GeneratorConfig
import com.only4.keel.plugin.pipeline.api.PipelineCapabilityActivation
import com.only4.keel.plugin.pipeline.api.PipelinePublicTasks
import com.only4.keel.plugin.pipeline.api.ProjectConfig
import com.only4.keel.plugin.pipeline.api.ProjectLayout
import com.only4.keel.plugin.pipeline.api.TemplateConfig
import com.only4.keel.plugin.pipeline.json.PipelineJson
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class FlowArtifactPlannerTest {
    private val jsonMapper = PipelineJson.newMapper()

    @Test
    fun `plans deterministic flow detail candidate and index artifacts under the fixed root`() {
        val model = CanonicalModel(
            analysisGraph = AnalysisGraphModel(
                inputDirs = listOf("app/build/cap4k-code-analysis"),
                nodes = listOf(
                    node("OrderController::submit", "controllermethod"),
                    node("SubmitOrderCmd", "command"),
                    node("SubmitOrderHandler", "commandhandler"),
                    node("Order::submit", "entitymethod"),
                    node("OrderSubmitted", "domainevent"),
                    node("IgnoredAggregate", "aggregate"),
                ),
                edges = listOf(
                    edge("OrderController::submit", "SubmitOrderCmd", "ControllerMethodToCommand"),
                    edge("SubmitOrderCmd", "SubmitOrderHandler", "CommandToCommandHandler"),
                    edge("SubmitOrderHandler", "Order::submit", "CommandHandlerToEntityMethod"),
                    edge("Order::submit", "OrderSubmitted", "EntityMethodToDomainEvent"),
                    edge("SubmitOrderHandler", "IgnoredAggregate", "CommandHandlerToAggregate"),
                ),
            ),
        )

        val planner = FlowArtifactPlanner()
        val plan = planner.plan(config(), model)

        assertEquals(PipelineCapabilityActivation.EXPLICIT_CONFIGURATION, planner.descriptor.activation)
        assertEquals(
            listOf(PipelinePublicTasks.ANALYSIS_PLAN, PipelinePublicTasks.ANALYSIS_GENERATE),
            planner.descriptor.tasks,
        )
        assertEquals(
            listOf(
                "build/keel/views/flows/ordercontroller-submit.json",
                "build/keel/views/flows/ordercontroller-submit.architecture.json",
                plan.contentPath("detail"),
                plan.contentPath("detail", ".architecture.json"),
                "build/keel/views/flows/index.json",
            ),
            plan.map(ArtifactPlanItem::outputPath),
        )
        assertTrue(plan.all { it.outputPath.startsWith("build/keel/views/flows/") })
        assertTrue(plan.all { it.resolvedOutputRoot == "build/keel/views/flows" })
        assertTrue(plan.all { it.outputKind == com.only4.keel.plugin.pipeline.api.ArtifactOutputKind.OUTPUT_ARTIFACT })
        assertTrue(plan.all { it.conflictPolicy == ConflictPolicy.OVERWRITE })

        val flow = plan.json("build/keel/views/flows/ordercontroller-submit.json")
        assertEquals(
            setOf("entry", "trigger", "nodes", "edges", "details", "digest"),
            flow.fieldNames().asSequence().toSet(),
        )
        assertEquals("OrderController::submit", flow.get("entry").get("id").asText())
        assertEquals("http", flow.get("trigger").asText())
        assertEquals(1, flow.get("details").size())
        val detailNode = flow.get("nodes").single { it.get("role").asText() == "detail" }
        assertEquals(detailNode.get("detail").asText(), flow.get("details").single().get("id").asText())
        assertFalse(flow.toString().contains("SubmitOrderHandler"))
        assertFalse(flow.toString().contains("Order::submit"))
        assertFalse(flow.toString().contains("IgnoredAggregate"))

        val detail = plan.json(plan.contentPath("detail"))
        assertEquals("OrderController::submit", detail.get("entryId").asText())
        assertEquals("SubmitOrderCmd", detail.get("from").asText())
        assertEquals("OrderSubmitted", detail.get("to").asText())
        assertTrue(detail.get("nodes").any { it.get("id").asText() == "SubmitOrderHandler" })
        assertTrue(detail.get("nodes").any { it.get("id").asText() == "Order::submit" })

        val index = plan.json("build/keel/views/flows/index.json")
        val indexEntry = index.get("flows").single()
        assertEquals("OrderController::submit", indexEntry.get("entryId").asText())
        assertEquals("controllermethod", indexEntry.get("entryType").asText())
        assertEquals("ordercontroller-submit.json", indexEntry.get("json").asText())
        assertEquals("ordercontroller-submit.architecture.json", indexEntry.get("architecture").asText())
        assertEquals(1, indexEntry.get("detailCount").asInt())
        assertEquals(0, index.get("skipped").size())
    }

    @Test
    fun `same graph planned twice is byte identical including candidate and index`() {
        val planner = FlowArtifactPlanner()
        val model = hiddenChainModel() + secondEntryModel()

        val first = planner.plan(config(), model)
        val second = planner.plan(config(), model)

        assertEquals(first.map(ArtifactPlanItem::outputPath), second.map(ArtifactPlanItem::outputPath))
        assertEquals(first.map(ArtifactPlanItem::templateId), second.map(ArtifactPlanItem::templateId))
        assertEquals(
            first.map { it.context["jsonContent"] as String },
            second.map { it.context["jsonContent"] as String },
        )
    }

    @Test
    fun `missing analysis graph still writes an index that records the skip reason`() {
        val plan = FlowArtifactPlanner().plan(config(), CanonicalModel())

        assertEquals(1, plan.size)
        assertEquals("flow/index.json.peb", plan.single().templateId)
        assertEquals("build/keel/views/flows/index.json", plan.single().outputPath)
        val index = jsonMapper.readTree(plan.single().context.getValue("jsonContent") as String)
        assertEquals(0, index.get("flows").size())
        assertEquals("no-analysis-graph", index.get("skipped").single().get("reason").asText())
    }

    @Test
    fun `query and capability entries are skipped without producing a flow`() {
        val model = CanonicalModel(
            analysisGraph = AnalysisGraphModel(
                inputDirs = listOf("app/build/cap4k-code-analysis"),
                nodes = listOf(
                    node("QueryController::get", "controllermethod"),
                    node("GetOrderQuery", "query"),
                    node("GetOrderQueryHandler", "queryhandler"),
                    node("OpsController::rebuild", "controllermethod"),
                    node("RebuildIndexCapability", "capability"),
                    node("RebuildIndexCapabilityHandler", "capabilityhandler"),
                ),
                edges = listOf(
                    edge("QueryController::get", "GetOrderQuery", "ControllerMethodToQuery"),
                    edge("GetOrderQuery", "GetOrderQueryHandler", "QueryToQueryHandler"),
                    edge("OpsController::rebuild", "RebuildIndexCapability", "ControllerMethodToCapability"),
                    edge("RebuildIndexCapability", "RebuildIndexCapabilityHandler", "CapabilityToCapabilityHandler"),
                ),
            ),
        )

        val plan = FlowArtifactPlanner().plan(config(), model)

        assertEquals(listOf("build/keel/views/flows/index.json"), plan.map(ArtifactPlanItem::outputPath))
        val index = plan.json("build/keel/views/flows/index.json")
        assertEquals(0, index.get("flows").size())
        assertEquals(
            listOf("OpsController::rebuild", "QueryController::get"),
            index.get("skipped").map { it.get("entryId").asText() },
        )
        assertTrue(index.get("skipped").all { it.get("reason").asText() == "not-a-command-entry" })
    }

    @Test
    fun `unknown adapter relationship neither becomes an entry nor a flow`() {
        val model = CanonicalModel(
            analysisGraph = AnalysisGraphModel(
                inputDirs = listOf("adapter/build/cap4k-code-analysis"),
                nodes = listOf(
                    node("OrderRpcAdapter::submit", "rpcadaptermethod"),
                    node("SubmitOrderCmd", "command"),
                ),
                edges = listOf(
                    edge("OrderRpcAdapter::submit", "SubmitOrderCmd", "RpcAdapterMethodToCommand"),
                ),
            ),
        )

        val plan = FlowArtifactPlanner().plan(config(), model)

        val index = plan.json("build/keel/views/flows/index.json")
        assertEquals(0, index.get("flows").size())
        assertEquals("not-a-command-entry", index.get("skipped").single().get("reason").asText())
        assertEquals("OrderRpcAdapter::submit", index.get("skipped").single().get("entryId").asText())
    }

    @Test
    fun `integration event with upstream stays in the triggering flow`() {
        val model = CanonicalModel(
            analysisGraph = AnalysisGraphModel(
                inputDirs = listOf("app/build/cap4k-code-analysis"),
                nodes = listOf(
                    node("OrderController::submit", "controllermethod"),
                    node("SubmitOrderCmd", "command"),
                    node("Order::submit", "entitymethod"),
                    node("OrderUpdated", "domainevent"),
                    node("MediaProcessedIntegrationEvent", "integrationevent"),
                    node("MediaProcessedIntegrationEventHandler", "integrationeventhandler"),
                    node("MediaProcessedCmd", "command"),
                    node("Media::process", "entitymethod"),
                ),
                edges = listOf(
                    edge("OrderController::submit", "SubmitOrderCmd", "ControllerMethodToCommand"),
                    edge("SubmitOrderCmd", "Order::submit", "CommandToEntityMethod"),
                    edge("Order::submit", "OrderUpdated", "EntityMethodToDomainEvent"),
                    edge("OrderUpdated", "MediaProcessedIntegrationEvent", "DomainEventToIntegrationEvent"),
                    edge("MediaProcessedIntegrationEvent", "MediaProcessedIntegrationEventHandler", "IntegrationEventToHandler"),
                    edge("MediaProcessedIntegrationEventHandler", "MediaProcessedCmd", "IntegrationEventHandlerToCommand"),
                    edge("MediaProcessedCmd", "Media::process", "CommandToEntityMethod"),
                ),
            ),
        )

        val plan = FlowArtifactPlanner().plan(config(), model)

        assertEquals(1, plan.count { it.templateId == "flow/entry.json.peb" })
        assertFalse(plan.any { it.outputPath.endsWith("mediaprocessedintegrationevent.json") })
        val flow = plan.json("build/keel/views/flows/ordercontroller-submit.json")
        assertTrue(flow.get("nodes").any { it.get("id").asText() == "MediaProcessedCmd" })
    }

    @Test
    fun `two hidden raw paths for one equivalence class merge into one detail subgraph`() {
        val model = CanonicalModel(
            analysisGraph = AnalysisGraphModel(
                inputDirs = listOf("app/build/cap4k-code-analysis"),
                nodes = listOf(
                    node("Job::run", "temporaltriggermethod"),
                    node("StartCmd", "command"),
                    node("HandlerA", "commandhandler"),
                    node("Aggregate::a", "entitymethod"),
                    node("HandlerB", "commandhandler"),
                    node("Aggregate::b", "entitymethod"),
                    node("Finished", "domainevent"),
                ),
                edges = listOf(
                    edge("Job::run", "StartCmd", "TemporalTriggerMethodToCommand"),
                    edge("StartCmd", "HandlerA", "CommandToCommandHandler"),
                    edge("HandlerA", "Aggregate::a", "CommandHandlerToEntityMethod"),
                    edge("Aggregate::a", "Finished", "EntityMethodToDomainEvent"),
                    edge("StartCmd", "HandlerB", "CommandToCommandHandler"),
                    edge("HandlerB", "Aggregate::b", "CommandHandlerToEntityMethod"),
                    edge("Aggregate::b", "Finished", "EntityMethodToDomainEvent"),
                ),
            ),
        )

        val plan = FlowArtifactPlanner().plan(config(), model)
        val flow = plan.json("build/keel/views/flows/job-run.json")
        assertEquals(1, flow.get("details").size())
        val detailId = flow.get("details").single().get("id").asText()
        val detail = plan.json("build/keel/views/flows/detail/$detailId.json")

        assertEquals(
            setOf("StartCmd", "HandlerA", "Aggregate::a", "HandlerB", "Aggregate::b", "Finished"),
            detail.get("nodes").map { it.get("id").asText() }.toSet(),
        )
        assertEquals(6, detail.get("edges").size())
        assertTrue(
            flow.get("edges").filter { it.get("from").asText() == "detail-$detailId" }
                .all { it.get("kind").asText() == "detail" },
        )
    }

    @Test
    fun `candidate follows archify architecture shape and links produced detail candidates`() {
        val plan = FlowArtifactPlanner().plan(config(), hiddenChainModel())
        val candidate = plan.json("build/keel/views/flows/ordercontroller-submit.architecture.json")

        assertEquals(
            setOf("schema_version", "diagram_type", "meta", "layout", "components", "connections"),
            candidate.fieldNames().asSequence().toSet(),
        )
        assertEquals(1, candidate.get("schema_version").asInt())
        assertEquals("architecture", candidate.get("diagram_type").asText())
        assertEquals("standard", candidate.get("meta").get("quality_profile").asText())
        assertEquals("ordercontroller-submit.html", candidate.get("meta").get("output").asText())
        assertEquals("auto", candidate.get("layout").get("mode").asText())
        val allowedTypes = setOf("frontend", "backend", "database", "cloud", "security", "messagebus", "external")
        assertTrue(candidate.get("components").all { it.get("type").asText() in allowedTypes })
        assertEquals(
            setOf("cloud", "backend", "messagebus"),
            candidate.get("components").map { it.get("type").asText() }.toSet(),
        )
        assertTrue(candidate.get("connections").all { it.get("variant").asText() == "emphasis" })
        assertTrue(candidate.get("connections").all { !it.has("label") })

        val drilldown = candidate.get("components").single { it.has("drilldowns") }
            .get("drilldowns").single()
        val detailId = drilldown.get("href").asText().removeSuffix(".html")
        assertTrue(plan.any { it.outputPath == "build/keel/views/flows/detail/$detailId.architecture.json" })
        assertTrue(candidate.get("components").none { it.has("pos") || it.has("size") })
    }

    @Test
    fun `index entries correspond to planned files and detail counts`() {
        val plan = FlowArtifactPlanner().plan(config(), hiddenChainModel())
        val index = plan.json("build/keel/views/flows/index.json")
        val outputPaths = plan.map(ArtifactPlanItem::outputPath).toSet()

        index.get("flows").forEach { flow ->
            assertTrue(outputPaths.contains("build/keel/views/flows/" + flow.get("json").asText()))
            assertTrue(outputPaths.contains("build/keel/views/flows/" + flow.get("architecture").asText()))
            val detailsOnDisk = plan.count {
                it.outputPath.startsWith("build/keel/views/flows/detail/") && it.outputPath.endsWith(".json") &&
                    !it.outputPath.endsWith(".architecture.json")
            }
            assertEquals(detailsOnDisk, flow.get("detailCount").asInt())
        }
    }

    @Test
    fun `labels keep raw analysis text without template escaping`() {
        val specialName = "quote \" slash \\ line\nnext &<>"
        val plan = FlowArtifactPlanner().plan(
            config(),
            CanonicalModel(
                analysisGraph = AnalysisGraphModel(
                    inputDirs = listOf("app/build/cap4k-code-analysis"),
                    nodes = listOf(
                        node("A-entry", "controllermethod").copy(name = "operation [POST /path/{id}]"),
                        node("B-command", "command").copy(name = specialName),
                    ),
                    edges = listOf(edge("A-entry", "B-command", "ControllerMethodToCommand")),
                ),
            ),
        )

        val flow = plan.json("build/keel/views/flows/a-entry.json")
        assertEquals("operation [POST /path/{id}]", flow.get("entry").get("label").asText())
        assertEquals(specialName, flow.get("nodes").single { it.get("id").asText() == "B-command" }.get("label").asText())
    }

    @Test
    fun `slug collisions append numeric suffixes in entry id order`() {
        val plan = FlowArtifactPlanner().plan(
            config(),
            CanonicalModel(
                analysisGraph = AnalysisGraphModel(
                    inputDirs = listOf("app/build/cap4k-code-analysis"),
                    nodes = listOf(
                        node("OrderController::submit", "controllermethod"),
                        node("OrderController submit", "controllermethod"),
                        node("SubmitOrderCmdA", "command"),
                        node("SubmitOrderCmdB", "command"),
                    ),
                    edges = listOf(
                        edge("OrderController::submit", "SubmitOrderCmdA", "ControllerMethodToCommand"),
                        edge("OrderController submit", "SubmitOrderCmdB", "ControllerMethodToCommand"),
                    ),
                ),
            ),
        )

        val jsonOutputs = plan.filter { it.templateId == "flow/entry.json.peb" }.map(ArtifactPlanItem::outputPath)
        assertEquals(
            listOf(
                "build/keel/views/flows/ordercontroller-submit.json",
                "build/keel/views/flows/ordercontroller-submit-2.json",
            ),
            jsonOutputs,
        )
    }

    @Test
    fun `fails clearly when a causal relationship endpoint is missing`() {
        val error = assertThrows(IllegalArgumentException::class.java) {
            projectCausalGraph(
                nodesById = mapOf("OrderController::submit" to node("OrderController::submit", "controllermethod")),
                edges = listOf(edge("OrderController::submit", "MissingCmd", "ControllerMethodToCommand")),
            )
        }

        assertEquals(
            "Flow causal relationship 'ControllerMethodToCommand' references missing toId 'MissingCmd'",
            error.message,
        )
    }

    @Test
    fun `projection keeps one equivalence class with all merged raw paths`() {
        val nodes = listOf(
            node("Job::run", "temporaltriggermethod"),
            node("StartCmd", "command"),
            node("HandlerA", "commandhandler"),
            node("Aggregate::a", "entitymethod"),
            node("HandlerB", "commandhandler"),
            node("Aggregate::b", "entitymethod"),
            node("Finished", "domainevent"),
        )
        val projection = projectCausalGraph(
            nodesById = nodes.associateBy(AnalysisNodeModel::id),
            edges = listOf(
                edge("Job::run", "StartCmd", "TemporalTriggerMethodToCommand"),
                edge("StartCmd", "HandlerA", "CommandToCommandHandler"),
                edge("HandlerA", "Aggregate::a", "CommandHandlerToEntityMethod"),
                edge("Aggregate::a", "Finished", "EntityMethodToDomainEvent"),
                edge("StartCmd", "HandlerB", "CommandToCommandHandler"),
                edge("HandlerB", "Aggregate::b", "CommandHandlerToEntityMethod"),
                edge("Aggregate::b", "Finished", "EntityMethodToDomainEvent"),
            ),
        )

        val folded = projection.edges.single { it.fromId == "StartCmd" && it.toId == "Finished" }
        assertEquals("CommandToDomainEvent", folded.type)
        assertEquals(2, folded.rawPaths.size)
        assertEquals(
            listOf(
                "StartCmd->HandlerA->Aggregate::a->Finished",
                "StartCmd->HandlerB->Aggregate::b->Finished",
            ),
            folded.rawPaths
                .map { path -> (listOf("StartCmd") + path.map(AnalysisEdgeModel::toId)).joinToString("->") }
                .sorted(),
        )
        assertTrue(folded.rawPaths.all { path ->
            path.map(AnalysisEdgeModel::type) ==
                listOf("CommandToCommandHandler", "CommandHandlerToEntityMethod", "EntityMethodToDomainEvent")
        })
    }

    private fun hiddenChainModel(): CanonicalModel = CanonicalModel(
        analysisGraph = AnalysisGraphModel(
            inputDirs = listOf("app/build/cap4k-code-analysis"),
            nodes = listOf(
                node("OrderController::submit", "controllermethod"),
                node("SubmitOrderCmd", "command"),
                node("SubmitOrderHandler", "commandhandler"),
                node("Order::submit", "entitymethod"),
                node("OrderSubmitted", "domainevent"),
            ),
            edges = listOf(
                edge("OrderController::submit", "SubmitOrderCmd", "ControllerMethodToCommand"),
                edge("SubmitOrderCmd", "SubmitOrderHandler", "CommandToCommandHandler"),
                edge("SubmitOrderHandler", "Order::submit", "CommandHandlerToEntityMethod"),
                edge("Order::submit", "OrderSubmitted", "EntityMethodToDomainEvent"),
            ),
        ),
    )

    private fun secondEntryModel(): CanonicalModel = CanonicalModel(
        analysisGraph = AnalysisGraphModel(
            inputDirs = listOf("app/build/cap4k-code-analysis"),
            nodes = listOf(
                node("OtherSchedule::run", "temporaltriggermethod"),
                node("OtherCmd", "command"),
                node("OtherHandler", "commandhandler"),
                node("Other::run", "entitymethod"),
                node("OtherDone", "domainevent"),
            ),
            edges = listOf(
                edge("OtherSchedule::run", "OtherCmd", "TemporalTriggerMethodToCommand"),
                edge("OtherCmd", "OtherHandler", "CommandToCommandHandler"),
                edge("OtherHandler", "Other::run", "CommandHandlerToEntityMethod"),
                edge("Other::run", "OtherDone", "EntityMethodToDomainEvent"),
            ),
        ),
    )

    private fun config(): ProjectConfig = ProjectConfig(
        basePackage = "com.acme.demo",
        layout = ProjectLayout.MULTI_MODULE,
        modules = emptyMap(),
        sources = emptyMap(),
        generators = mapOf("flow" to GeneratorConfig()),
        templates = TemplateConfig("ddd-default", emptyList(), ConflictPolicy.SKIP),
    )

    private fun node(id: String, type: String): AnalysisNodeModel =
        AnalysisNodeModel(
            id = id,
            name = id,
            fullName = id,
            type = type,
        )

    private fun edge(fromId: String, toId: String, type: String, label: String? = null): AnalysisEdgeModel =
        AnalysisEdgeModel(
            fromId = fromId,
            toId = toId,
            type = type,
            label = label,
        )

    private fun List<ArtifactPlanItem>.contentPath(kind: String, suffix: String = ".json"): String {
        val candidate = first { it.outputPath.startsWith("build/keel/views/flows/detail/") && it.outputPath.endsWith(suffix) }
        return candidate.outputPath
    }

    private fun List<ArtifactPlanItem>.json(outputPath: String): JsonNode {
        val item = single { it.outputPath == outputPath }
        return jsonMapper.readTree(item.context.getValue("jsonContent") as String)
    }
}

private operator fun CanonicalModel.plus(other: CanonicalModel): CanonicalModel {
    val left = requireNotNull(analysisGraph)
    val right = requireNotNull(other.analysisGraph)
    return CanonicalModel(
        analysisGraph = AnalysisGraphModel(
            inputDirs = (left.inputDirs + right.inputDirs).distinct(),
            nodes = left.nodes + right.nodes,
            edges = left.edges + right.edges,
        ),
    )
}
