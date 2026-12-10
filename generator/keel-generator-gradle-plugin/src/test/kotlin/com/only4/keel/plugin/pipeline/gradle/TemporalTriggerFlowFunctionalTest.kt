package com.only4.keel.plugin.pipeline.gradle

import com.only4.keel.plugin.pipeline.json.PipelineJson
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.nio.file.Files
import kotlin.io.path.ExperimentalPathApi
import kotlin.io.path.readText

class TemporalTriggerFlowFunctionalTest {
    private val jsonMapper = PipelineJson.newMapper()

    @OptIn(ExperimentalPathApi::class)
    @Test
    fun `compiled scheduled method produces temporal flow data candidate and detail artifacts`() {
        val projectDir = Files.createTempDirectory("pipeline-functional-temporal-trigger")
        FunctionalFixtureSupport.copyCompileFixture(projectDir, "temporal-trigger-flow-compile-sample")

        val result = FunctionalFixtureSupport.runner(
            projectDir,
            "cap4kAnalysisPlan",
            "cap4kAnalysisGenerate",
        ).build()

        val analysisDir = projectDir.resolve("build/cap4k-code-analysis")
        val nodesText = analysisDir.resolve("nodes.json").readText()
        val relsText = analysisDir.resolve("rels.json").readText()
        val flowDir = projectDir.resolve("build/keel/views/flows")
        val entryFile = flowDir.resolve("demo-catalogschedule-refresh.json")
        val candidateFile = flowDir.resolve("demo-catalogschedule-refresh.architecture.json")
        val indexFile = flowDir.resolve("index.json")

        assertTrue(result.output.contains("BUILD SUCCESSFUL"), result.output)
        assertTrue(nodesText.contains("\"id\":\"demo.CatalogSchedule::refresh\""), nodesText)
        assertTrue(nodesText.contains("\"type\":\"temporaltriggermethod\""), nodesText)
        assertTrue(relsText.contains("TemporalTriggerMethodToCommand"), relsText)
        assertFalse(nodesText.contains("commandsendermethod"), nodesText)
        assertFalse(relsText.contains("CommandSenderMethodToCommand"), relsText)
        assertFalse(nodesText.contains("demo.CatalogSchedule::helper"), nodesText)
        assertFalse(relsText.contains("demo.CatalogSchedule::helper"), relsText)

        assertTrue(entryFile.toFile().exists())
        assertTrue(candidateFile.toFile().exists())
        assertTrue(indexFile.toFile().exists())

        val entry = jsonMapper.readTree(entryFile.toFile())
        val index = jsonMapper.readTree(indexFile.toFile())
        val candidate = jsonMapper.readTree(candidateFile.toFile())

        assertEquals("demo.CatalogSchedule::refresh", entry.get("entry").get("id").asText())
        assertEquals("temporal", entry.get("trigger").asText())
        assertEquals("demo.CatalogSchedule::refresh", entry.get("nodes").first().get("id").asText())
        assertEquals("trigger", entry.get("nodes").first().get("role").asText())
        assertEquals(
            "TemporalTriggerMethodToCommand",
            entry.get("edges").single().get("kind").asText(),
        )
        assertEquals(1, index.get("flows").size())
        assertEquals("temporaltriggermethod", index.get("flows").single().get("entryType").asText())
        assertEquals("architecture", candidate.get("diagram_type").asText())
        assertFalse(projectDir.resolve("flows/index.json").toFile().exists())
        assertFalse(projectDir.resolve("build/keel/views/flows/demo-catalogschedule-refresh.mmd").toFile().exists())
    }

    @OptIn(ExperimentalPathApi::class)
    @Test
    fun `endpoint contract metadata and local dispatch do not create actor flows`() {
        val projectDir = Files.createTempDirectory("pipeline-functional-endpoint-flow-negative")
        FunctionalFixtureSupport.copyCompileFixture(projectDir, "endpoint-flow-negative-compile-sample")

        val result = FunctionalFixtureSupport.runner(
            projectDir,
            "cap4kAnalysisPlan",
            "cap4kAnalysisGenerate",
        ).build()

        val analysisDir = projectDir.resolve("build/cap4k-code-analysis")
        val nodesText = analysisDir.resolve("nodes.json").readText()
        val relsText = analysisDir.resolve("rels.json").readText()
        val designText = analysisDir.resolve("design-elements.json").readText()
        val flowDir = projectDir.resolve("build/keel/views/flows")
        val index = jsonMapper.readTree(flowDir.resolve("index.json").toFile())

        assertTrue(result.output.contains("BUILD SUCCESSFUL"), result.output)
        assertTrue(designText.contains("\"tag\":\"endpoint\""), designText)
        assertTrue(designText.contains("\"operationName\":\"booking.create\""), designText)
        assertFalse(nodesText.contains("CreateBookingEndpoint"), nodesText)
        assertFalse(nodesText.contains("\"type\":\"actor\""), nodesText)
        assertFalse(relsText.contains("Endpoint"), relsText)
        assertEquals(0, index.get("flows").size())
        assertEquals(0, index.get("skipped").size())
        assertEquals(
            listOf("index.json"),
            Files.list(flowDir).use { stream -> stream.map { it.fileName.toString() }.sorted().toList() },
        )
    }
}
