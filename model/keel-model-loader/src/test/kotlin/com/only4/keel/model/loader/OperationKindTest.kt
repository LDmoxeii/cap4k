package com.only4.keel.model.loader

import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Path

class OperationKindTest {

    @TempDir
    lateinit var tempDir: Path

    @Test
    fun operationRequiresContext() {
        TestModels.write(
            tempDir, "no-context.model.yaml",
            """
            project:
              name: no-context
            operations:
              SubmitWebsiteDemand:
                kind: command
            """,
        )
        val error = TestModels.assertModelError(
            ErrorCode.MODEL_SHAPE,
            "no-context.model.yaml",
            "operations.SubmitWebsiteDemand",
        ) { TestModels.loadDir(tempDir) }
        assertTrue(error.message!!.contains("context"))
    }

    @Test
    fun endpointHasNoOperationBinding() {
        TestModels.write(
            tempDir, "bound.model.yaml",
            """
            project:
              name: bound
            endpoints:
              AcceptWebsiteDemand:
                transport: http
                method: POST
                path: /website/demand/{id}/accept
                operation: AcceptWebsiteDemand
            """,
        )
        val error = TestModels.assertModelError(
            ErrorCode.MODEL_SHAPE,
            "bound.model.yaml",
            "endpoints.AcceptWebsiteDemand.operation",
        ) { TestModels.loadDir(tempDir) }
        assertTrue(error.message!!.contains("operation"))
    }
}
