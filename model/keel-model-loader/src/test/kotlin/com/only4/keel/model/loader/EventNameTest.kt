package com.only4.keel.model.loader

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Path

class EventNameTest {

    @TempDir
    lateinit var tempDir: Path

    @Test
    fun integrationRequiresEventName() {
        TestModels.write(
            tempDir, "integration.model.yaml",
            """
            project:
              name: integration
            aggregates:
              WebsiteDemand:
                fields:
                  id: { type: uuid }
            events:
              WebsiteDemandSubmitted:
                kind: integration
                aggregate: WebsiteDemand
            """,
        )
        TestModels.assertModelError(
            ErrorCode.MODEL_SHAPE,
            "integration.model.yaml",
            "events.WebsiteDemandSubmitted.eventName",
        ) { TestModels.loadDir(tempDir) }
    }

    @Test
    fun domainEventHasNoEventName() {
        TestModels.write(
            tempDir, "domain.model.yaml",
            """
            project:
              name: domain
            aggregates:
              WebsiteDemand:
                fields:
                  id: { type: uuid }
            events:
              WebsiteDemandAccepted:
                kind: domain
                aggregate: WebsiteDemand
                eventName: website.demand.accepted
            """,
        )
        TestModels.assertModelError(
            ErrorCode.MODEL_SHAPE,
            "domain.model.yaml",
            "events.WebsiteDemandAccepted.eventName",
        ) { TestModels.loadDir(tempDir) }

        val persistDir = tempDir.resolve("persist")
        TestModels.write(
            persistDir, "persist.model.yaml",
            """
            project:
              name: persist
            aggregates:
              WebsiteDemand:
                fields:
                  id: { type: uuid }
            events:
              WebsiteDemandAccepted:
                kind: domain
                aggregate: WebsiteDemand
                persist: true
            """,
        )
        TestModels.assertModelError(
            ErrorCode.MODEL_SHAPE,
            "persist.model.yaml",
            "events.WebsiteDemandAccepted.persist",
        ) { TestModels.loadDir(persistDir) }
    }

    @Test
    fun integrationEventNameIsKept() {
        val event = TestModels.loadExamples().events.getValue("WebsiteDemandSubmitted")
        assertEquals("website.demand.submitted", event.eventName)
    }
}
