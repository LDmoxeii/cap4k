package com.only4.keel.model.schema

import com.fasterxml.jackson.databind.ObjectMapper
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows

class OperationShapeTest {

    private val json = ObjectMapper()

    @Test
    fun operationRejectsAggregatesKey() {
        val model = json.readTree(
            """
            {"operations":{"SubmitWebsiteDemand":{
              "kind":"command","context":"website.demand","aggregates":["WebsiteCustomer"]
            }}}
            """.trimIndent(),
        )
        val error = assertThrows<ModelShapeException> { ModelSchema.validate(model, "slice.model.yaml") }
        assertEquals("operations.SubmitWebsiteDemand.aggregates", error.path)
    }
}
