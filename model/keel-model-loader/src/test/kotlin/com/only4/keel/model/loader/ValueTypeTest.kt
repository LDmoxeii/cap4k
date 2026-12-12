package com.only4.keel.model.loader

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Path

class ValueTypeTest {

    @TempDir
    lateinit var tempDir: Path

    @Test
    fun parsesListAndMap() {
        val output = TestModels.loadExamples()
            .operations.getValue("PageWebsiteDemandFollowUps")
            .output
        assertEquals("list<DemandSummary>", output.getValue("items").type.text)
        assertEquals("map<string,int>", output.getValue("statusCounts").type.text)
    }

    @Test
    fun parsesDirectOperationAggregateIdAndPreservesCanonicalText() {
        writeAggregateIdOperation("id<WebsiteDemand>")
        val model = TestModels.loadDir(tempDir)
        val operation = model.operations.getValue("AcceptDemand")
        assertEquals(FieldType.AggregateId("WebsiteDemand"), operation.input.getValue("demandId").type)
        assertEquals("operation.model.yaml", operation.input.getValue("demandId").sourceFile)
        assertEquals(true, operation.input.getValue("demandId").required)
        assertEquals(false, operation.output.getValue("demandId").required)
        assertEquals(FieldType.Named("uuid"), operation.output.getValue("opaqueId").type)
        assertEquals(true, model.canonicalYaml().contains("id<WebsiteDemand>"))
    }

    @Test
    fun reportsUnknownAggregateIdAtOperationField() {
        writeAggregateIdOperation("id<Missing>")
        TestModels.assertModelError(
            ErrorCode.UNRESOLVED_REFERENCE, "operation.model.yaml", "operations.AcceptDemand.input.demandId.type",
        ) { TestModels.loadDir(tempDir) }
    }

    @Test
    fun rejectsAggregateIdInsideContainer() {
        writeAggregateIdOperation("list<id<WebsiteDemand>>")
        TestModels.assertModelError(
            ErrorCode.MODEL_SHAPE, "operation.model.yaml", "operations.AcceptDemand.input.demandId.type",
        ) { TestModels.loadDir(tempDir) }
    }

    private fun writeAggregateIdOperation(type: String) {
        TestModels.write(
            tempDir, "operation.model.yaml",
            """
            project:
              name: website
            contexts:
              website.demand: {}
            aggregates:
              WebsiteDemand:
                context: website.demand
                table: website_demand
                fields:
                  id: { type: uuid, managed: identifier.uuid7 }
            operations:
              AcceptDemand:
                kind: command
                context: website.demand
                input:
                  demandId: { type: "$type", required: true }
                output:
                  demandId: { type: "id<WebsiteDemand>" }
                  opaqueId: { type: uuid }
            """,
        )
    }

    @Test
    fun nestedContainerFails() {
        TestModels.write(
            tempDir, "nested.model.yaml",
            """
            project:
              name: nested
            contexts:
              website.demand: {}
            operations:
              PageWebsiteDemandFollowUps:
                kind: query
                context: website.demand
                output:
                  items: { type: "list<list<string>>", required: true }
            """,
        )
        TestModels.assertModelError(
            ErrorCode.MODEL_SHAPE,
            "nested.model.yaml",
            "operations.PageWebsiteDemandFollowUps.output.items.type",
        ) { TestModels.loadDir(tempDir) }
    }

    @Test
    fun unknownElementTypeFails() {
        TestModels.write(
            tempDir, "missing.model.yaml",
            """
            project:
              name: missing
            contexts:
              website.demand: {}
            operations:
              PageWebsiteDemandFollowUps:
                kind: query
                context: website.demand
                output:
                  items: { type: "list<Missing>", required: true }
            """,
        )
        TestModels.assertModelError(
            ErrorCode.UNRESOLVED_REFERENCE,
            "missing.model.yaml",
            "operations.PageWebsiteDemandFollowUps.output.items.type",
        ) { TestModels.loadDir(tempDir) }
    }
}
