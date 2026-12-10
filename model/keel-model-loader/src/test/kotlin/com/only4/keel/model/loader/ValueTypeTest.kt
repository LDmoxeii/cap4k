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
