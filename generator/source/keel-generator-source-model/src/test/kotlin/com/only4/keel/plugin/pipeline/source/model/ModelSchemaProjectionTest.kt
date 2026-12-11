package com.only4.keel.plugin.pipeline.source.model

import com.only4.keel.model.loader.KeelModelLoader
import com.only4.keel.model.loader.ModelPaths
import java.nio.file.Path
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class ModelSchemaProjectionTest {

    private fun examplesDir(): Path = Path.of("..", "..", "..", "model", "examples")
        .toAbsolutePath()
        .normalize()

    private fun load() = KeelModelLoader.load(
        ModelPaths(
            examplesDir(),
            listOf(
                "_shared.model.yaml",
                "website-customer.model.yaml",
                "website-demand.model.yaml",
                "website-demand.api.model.yaml",
            ),
        ),
    )

    @Test
    fun `aggregates become tables with primary key managed policy and reference`() {
        val snapshot = ModelSchemaProjection.project(load())

        assertEquals(
            listOf("website_customer", "website_demand"),
            snapshot.tables.map { it.tableName }.sorted(),
        )
        val customer = snapshot.tables.single { it.tableName == "website_customer" }
        assertEquals(listOf("id"), customer.primaryKey)
        assertEquals(
            "scope.tenant",
            customer.columns.single { it.name == "tenant_id" }.managedPolicyKey,
        )
        assertTrue(customer.columns.single { it.name == "updated_user_id" }.nullable)

        val demand = snapshot.tables.single { it.tableName == "website_demand" }
        val customerId = demand.columns.single { it.name == "customer_id" }
        assertEquals("WebsiteCustomer", customerId.refAggregate)
        assertEquals("VARCHAR", customerId.dbType)
        assertEquals(36, customerId.columnSize)
    }

    @Test
    fun `enum field keeps declared type binding`() {
        val demand = ModelSchemaProjection.project(load())
            .tables.single { it.tableName == "website_demand" }

        val status = demand.columns.single { it.name == "status" }
        assertEquals("DemandStatus", status.typeBinding)
        assertEquals("DemandStatus", status.kotlinType)
    }
}
