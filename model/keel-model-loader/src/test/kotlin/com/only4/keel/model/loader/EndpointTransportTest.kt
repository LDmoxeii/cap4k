package com.only4.keel.model.loader

import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Path

class EndpointTransportTest {

    @TempDir
    lateinit var tempDir: Path

    @Test
    fun eventTransportRequiresEvent() {
        TestModels.write(
            tempDir, "no-event.model.yaml",
            """
            project:
              name: no-event
            endpoints:
              WebsiteDemandCallback:
                transport: event
            """,
        )
        TestModels.assertModelError(
            ErrorCode.MODEL_SHAPE,
            "no-event.model.yaml",
            "endpoints.WebsiteDemandCallback.event",
        ) { TestModels.loadDir(tempDir) }
    }

    @Test
    fun eventTransportForbidsRoute() {
        TestModels.write(
            tempDir, "route.model.yaml",
            """
            project:
              name: route
            endpoints:
              WebsiteDemandCallback:
                transport: event
                event: crm.demand.updated
                method: POST
            """,
        )
        TestModels.assertModelError(
            ErrorCode.MODEL_SHAPE,
            "route.model.yaml",
            "endpoints.WebsiteDemandCallback.method",
        ) { TestModels.loadDir(tempDir) }
    }

    @Test
    fun eventTransportOnlyEntersEndpoints() {
        val model = TestModels.loadExamples()
        val callback = model.endpoints.getValue("WebsiteDemandCallback")
        assertNull(callback.method)
        assertNull(callback.path)
        assertNull(model.events["WebsiteDemandCallback"])
    }
}
