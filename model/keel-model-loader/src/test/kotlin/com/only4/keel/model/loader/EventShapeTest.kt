package com.only4.keel.model.loader

import com.fasterxml.jackson.databind.ObjectMapper
import com.only4.keel.model.schema.ModelSchema
import com.only4.keel.model.schema.ModelShapeException
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Path

class EventShapeTest {

    @TempDir
    lateinit var tempDir: Path

    private val json = ObjectMapper()

    @Test
    fun eventRequiresAggregate() {
        val model = json.readTree("""{"events":{"WebsiteDemandAccepted":{"kind":"domain"}}}""")
        val error = assertThrows<ModelShapeException> { ModelSchema.validate(model, "slice.model.yaml") }
        assertEquals("events.WebsiteDemandAccepted", error.path)
    }

    @Test
    fun eventAggregateMustResolve() {
        TestModels.write(
            tempDir, "event.model.yaml",
            """
            project:
              name: event
            events:
              WebsiteDemandAccepted:
                kind: domain
                aggregate: MissingAggregate
            """,
        )
        TestModels.assertModelError(
            ErrorCode.UNRESOLVED_REFERENCE,
            "event.model.yaml",
            "events.WebsiteDemandAccepted.aggregate",
        ) { TestModels.loadDir(tempDir) }
    }

    @Test
    fun eventKindIsEnumerated() {
        val model = json.readTree(
            """{"events":{"WebsiteDemandAccepted":{"kind":"other","aggregate":"WebsiteDemand"}}}""",
        )
        val error = assertThrows<ModelShapeException> { ModelSchema.validate(model, "slice.model.yaml") }
        assertEquals("events.WebsiteDemandAccepted.kind", error.path)
    }

    @Test
    fun eventFieldsAllowContainersAndReadModel() {
        TestModels.write(
            tempDir, "event-fields.model.yaml",
            """
            project:
              name: event-fields
            contexts:
              website.demand: {}
            aggregates:
              WebsiteDemand:
                context: website.demand
                fields:
                  id: { type: uuid }
            types:
              DemandSummary:
                kind: read-model
                fields:
                  demandId: { type: uuid, required: true }
            events:
              WebsiteDemandAccepted:
                kind: domain
                aggregate: WebsiteDemand
                fields:
                  items: { type: "list<DemandSummary>", required: true }
                  statusCounts: { type: "map<string,int>" }
            """,
        )
        val event = TestModels.loadDir(tempDir).events.getValue("WebsiteDemandAccepted")
        assertEquals("list<DemandSummary>", event.fields.getValue("items").type.text)
        assertEquals("map<string,int>", event.fields.getValue("statusCounts").type.text)
    }

    @Test
    fun eventFieldsRejectModelFieldAttributes() {
        TestModels.write(
            tempDir, "event-column.model.yaml",
            """
            project:
              name: event-column
            aggregates:
              WebsiteDemand:
                fields:
                  id: { type: uuid }
            events:
              WebsiteDemandAccepted:
                kind: domain
                aggregate: WebsiteDemand
                fields:
                  demandId: { type: uuid, column: demand_id }
            """,
        )
        TestModels.assertModelError(
            ErrorCode.MODEL_SHAPE,
            "event-column.model.yaml",
            "events.WebsiteDemandAccepted.fields.demandId.column",
        ) { TestModels.loadDir(tempDir) }
    }
}
