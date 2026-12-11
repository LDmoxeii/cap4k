package com.only4.keel.plugin.pipeline.generator.flow

import com.fasterxml.jackson.databind.JsonNode
import com.only4.keel.plugin.pipeline.api.AnalysisEdgeModel
import com.only4.keel.plugin.pipeline.api.AnalysisGraphModel
import com.only4.keel.plugin.pipeline.api.AnalysisNodeModel
import com.only4.keel.plugin.pipeline.api.ArtifactPlanItem
import com.only4.keel.plugin.pipeline.api.CanonicalModel
import com.only4.keel.plugin.pipeline.api.ConflictPolicy
import com.only4.keel.plugin.pipeline.api.GeneratorConfig
import com.only4.keel.plugin.pipeline.api.ProjectConfig
import com.only4.keel.plugin.pipeline.api.ProjectLayout
import com.only4.keel.plugin.pipeline.api.TemplateConfig
import com.only4.keel.plugin.pipeline.json.PipelineJson
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class TemporalTriggerFlowTest {
    private val jsonMapper = PipelineJson.newMapper()

    @Test
    fun `temporal trigger method produces flow data candidate and index without endpoint binding`() {
        val plan = plan(
            nodes = listOf(
                node("demo.CatalogSchedule::refresh", "temporaltriggermethod"),
                node("demo.RefreshCatalogCmd", "command"),
            ),
            edges = listOf(
                edge(
                    "demo.CatalogSchedule::refresh",
                    "demo.RefreshCatalogCmd",
                    "TemporalTriggerMethodToCommand",
                ),
            ),
        )

        assertEquals(3, plan.size)
        val flow = plan.json("build/keel/views/flows/demo-catalogschedule-refresh.json")
        val index = plan.json("build/keel/views/flows/index.json")

        assertEquals("demo.CatalogSchedule::refresh", flow.get("entry").get("id").asText())
        assertEquals("temporal", flow.get("trigger").asText())
        assertEquals("demo.CatalogSchedule::refresh", flow.get("nodes").first().get("id").asText())
        assertEquals("trigger", flow.get("nodes").first().get("role").asText())
        assertEquals("demo.RefreshCatalogCmd", flow.get("nodes").last().get("id").asText())
        assertEquals("command", flow.get("nodes").last().get("role").asText())
        assertEquals(
            "TemporalTriggerMethodToCommand",
            flow.get("edges").single().get("kind").asText(),
        )
        assertEquals(1, index.get("flows").size())
        assertEquals("temporaltriggermethod", index.get("flows").single().get("entryType").asText())
    }

    @Test
    fun `temporal trigger method with only query and capability evidence is skipped`() {
        val plan = plan(
            nodes = listOf(
                node("demo.CatalogSchedule::inspect", "temporaltriggermethod"),
                node("demo.ReadCatalogQuery", "query"),
                node("demo.RefreshSearchCapability", "capability"),
            ),
            edges = listOf(
                edge("demo.CatalogSchedule::inspect", "demo.ReadCatalogQuery", "QuerySenderMethodToQuery"),
                edge(
                    "demo.CatalogSchedule::inspect",
                    "demo.RefreshSearchCapability",
                    "CapabilitySenderMethodToCapability",
                ),
            ),
        )

        val index = plan.json("build/keel/views/flows/index.json")
        assertEquals(0, index.get("flows").size())
        assertEquals("not-a-command-entry", index.get("skipped").single().get("reason").asText())
    }

    @Test
    fun `sender shaped observation is not a concrete trigger entry`() {
        val plan = plan(
            nodes = listOf(
                node("demo.OrderRpc::submit", "rpcsendermethod"),
                node("demo.SubmitOrderCmd", "command"),
            ),
            edges = listOf(
                edge("demo.OrderRpc::submit", "demo.SubmitOrderCmd", "RpcSenderMethodToCommand"),
            ),
        )

        val index = plan.json("build/keel/views/flows/index.json")
        assertEquals(0, index.get("flows").size())
        assertFalse(index.get("skipped").any { it.get("entryId").asText() == "demo.OrderRpc::submit" })
    }

    @Test
    fun `trigger relationship prefix must match the concrete source node type`() {
        val plan = plan(
            nodes = listOf(
                node("demo.CatalogSchedule::refresh", "temporaltriggermethod"),
                node("demo.RefreshCatalogCmd", "command"),
            ),
            edges = listOf(
                edge("demo.CatalogSchedule::refresh", "demo.RefreshCatalogCmd", "ControllerMethodToCommand"),
            ),
        )

        assertEquals(0, plan.json("build/keel/views/flows/index.json").get("flows").size())
    }

    @Test
    fun `unknown adapter relationship does not become a flow trigger by suffix`() {
        val plan = plan(
            nodes = listOf(
                node("demo.OrderCli::submit", "climethod"),
                node("demo.SubmitOrderCmd", "command"),
            ),
            edges = listOf(
                edge("demo.OrderCli::submit", "demo.SubmitOrderCmd", "CliMethodToCommand"),
            ),
        )

        assertEquals(0, plan.json("build/keel/views/flows/index.json").get("flows").size())
    }

    @Test
    fun `endpoint http command binding is one actor root while query binding is graph only`() {
        val commandPlan = plan(
            nodes = listOf(node("endpoint-http:booking.create", "endpointhttpbinding"), node("demo.CreateBookingCmd", "command")),
            edges = listOf(edge("endpoint-http:booking.create", "demo.CreateBookingCmd", "EndpointHttpBindingToCommand")),
        )
        assertEquals(3, commandPlan.size)
        val commandFlow = commandPlan.json("build/keel/views/flows/endpoint-http-booking-create.json")
        assertEquals("http", commandFlow.get("trigger").asText())
        assertEquals(
            "endpoint-http:booking.create",
            commandPlan.json("build/keel/views/flows/index.json").get("flows").single().get("entryId").asText(),
        )

        val queryPlan = plan(
            nodes = listOf(node("endpoint-http:booking.read", "endpointhttpbinding"), node("demo.ReadBookingQuery", "query")),
            edges = listOf(edge("endpoint-http:booking.read", "demo.ReadBookingQuery", "EndpointHttpBindingToQuery")),
        )
        assertEquals(listOf("build/keel/views/flows/index.json"), queryPlan.map(ArtifactPlanItem::outputPath))
        assertEquals(0, queryPlan.json("build/keel/views/flows/index.json").get("flows").size())
    }

    @Test
    fun `endpoint rpc provider command binding is actor root while query binding is graph only`() {
        val commandPlan = plan(
            nodes = listOf(node("endpoint-rpc:booking-service:booking.create", "endpointrpcproviderbinding"), node("demo.CreateBookingCmd", "command")),
            edges = listOf(edge("endpoint-rpc:booking-service:booking.create", "demo.CreateBookingCmd", "EndpointRpcProviderBindingToCommand")),
        )
        assertEquals(3, commandPlan.size)
        assertEquals(
            "rpc",
            commandPlan.json("build/keel/views/flows/endpoint-rpc-booking-service-booking-create.json")
                .get("trigger").asText(),
        )

        val queryPlan = plan(
            nodes = listOf(node("endpoint-rpc:booking-service:booking.read", "endpointrpcproviderbinding"), node("demo.ReadBookingQuery", "query")),
            edges = listOf(edge("endpoint-rpc:booking-service:booking.read", "demo.ReadBookingQuery", "EndpointRpcProviderBindingToQuery")),
        )
        assertEquals(0, queryPlan.json("build/keel/views/flows/index.json").get("flows").size())
    }

    @Test
    fun `http and rpc provider bindings for one operation remain two roots with shared command`() {
        val plan = plan(
            nodes = listOf(
                node("endpoint-http:booking.create", "endpointhttpbinding"),
                node("endpoint-rpc:booking-service:booking.create", "endpointrpcproviderbinding"),
                node("demo.CreateBookingCmd", "command"),
            ),
            edges = listOf(
                edge("endpoint-http:booking.create", "demo.CreateBookingCmd", "EndpointHttpBindingToCommand"),
                edge(
                    "endpoint-rpc:booking-service:booking.create",
                    "demo.CreateBookingCmd",
                    "EndpointRpcProviderBindingToCommand",
                ),
            ),
        )

        assertEquals(5, plan.size)
        val index = plan.json("build/keel/views/flows/index.json")
        assertEquals(2, index.get("flows").size())
        val entries = plan.filter { it.templateId == "flow/entry.json.peb" }
            .map { it.context.getValue("jsonContent") as String }
        assertEquals(2, entries.size)
        assertTrue(entries.any { it.contains("endpoint-http:booking.create") })
        assertTrue(entries.any { it.contains("endpoint-rpc:booking-service:booking.create") })
        assertTrue(entries.all { it.contains("demo.CreateBookingCmd") })
        assertFalse(entries.any { it.contains("Handler") })
    }

    private fun plan(
        nodes: List<AnalysisNodeModel>,
        edges: List<AnalysisEdgeModel>,
    ) = FlowArtifactPlanner().plan(
        ProjectConfig(
            basePackage = "demo",
            layout = ProjectLayout.SINGLE_MODULE,
            modules = emptyMap(),
            sources = emptyMap(),
            generators = mapOf("flow" to GeneratorConfig()),
            templates = TemplateConfig("ddd-default", emptyList(), ConflictPolicy.SKIP),
        ),
        CanonicalModel(
            analysisGraph = AnalysisGraphModel(
                inputDirs = listOf("build/cap4k-code-analysis"),
                nodes = nodes,
                edges = edges,
            ),
        ),
    )

    private fun node(id: String, type: String) = AnalysisNodeModel(id, id, id, type)

    private fun edge(fromId: String, toId: String, type: String) = AnalysisEdgeModel(fromId, toId, type)

    private fun List<ArtifactPlanItem>.json(outputPath: String): JsonNode {
        val item = single { it.outputPath == outputPath }
        return jsonMapper.readTree(item.context.getValue("jsonContent") as String)
    }
}
