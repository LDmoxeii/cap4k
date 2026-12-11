package com.only4.keel.model.loader

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Path

class OperationIdTest {

    @TempDir
    lateinit var tempDir: Path

    @Test
    fun explicitOperationIdIsKept() {
        val model = TestModels.loadExamples()
        val endpoint = model.endpoints.getValue("AcceptWebsiteDemand")
        assertEquals("website.demand.accept", endpoint.operationId)
        assertEquals("website.demand.accept", endpoint.resolvedOperationId)
        val canonical = TestModels.parseYaml(model.canonicalYaml())
        assertEquals(
            "website.demand.accept",
            canonical.get("endpoints").get("AcceptWebsiteDemand").get("operationId").asText(),
        )
    }

    @Test
    fun operationIdDerivesFromLogicalName() {
        val endpoint = TestModels.loadExamples().endpoints.getValue("WebsiteDemandCallback")
        assertEquals(null, endpoint.operationId)
        assertEquals("website-demand-callback", endpoint.resolvedOperationId)
    }

    @Test
    fun derivedOperationIdIsOmitted() {
        val canonical = TestModels.parseYaml(TestModels.loadExamples().canonicalYaml())
        val callback = canonical.get("endpoints").get("WebsiteDemandCallback")
        assertFalse(callback.has("operationId"))

        TestModels.write(
            tempDir, "redundant.model.yaml",
            """
            project:
              name: redundant
            contexts:
              demo: {}
            endpoints:
              WebsiteDemandCallback:
                transport: event
                context: demo
                event: crm.demand.updated
                operationId: website-demand-callback
            """,
        )
        val redundant = TestModels.parseYaml(TestModels.loadDir(tempDir).canonicalYaml())
        assertFalse(redundant.get("endpoints").get("WebsiteDemandCallback").has("operationId"))
    }

    @Test
    fun invalidOperationIdFails() {
        TestModels.write(
            tempDir, "bad-id.model.yaml",
            """
            project:
              name: bad-id
            contexts:
              demo: {}
            endpoints:
              SubmitWebsiteDemand:
                transport: http
                context: demo
                method: POST
                path: /website/demand/submit
                operationId: Submit_Website
            """,
        )
        TestModels.assertModelError(
            ErrorCode.MODEL_SHAPE,
            "bad-id.model.yaml",
            "endpoints.SubmitWebsiteDemand.operationId",
        ) { TestModels.loadDir(tempDir) }
    }
}
