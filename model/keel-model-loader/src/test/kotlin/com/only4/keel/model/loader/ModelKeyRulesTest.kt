package com.only4.keel.model.loader

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Path

class ModelKeyRulesTest {

    @TempDir
    lateinit var tempDir: Path

    @Test
    fun httpEndpointWithoutContextFails() {
        TestModels.write(
            tempDir, "slice.model.yaml",
            """
            project: { name: demo }
            contexts: { demo: {} }
            endpoints:
              SubmitOrder:
                transport: http
                method: POST
                path: /order
            """,
        )
        TestModels.assertModelError(
            ErrorCode.MODEL_SHAPE, "slice.model.yaml", "endpoints.SubmitOrder.context",
        ) { TestModels.loadDir(tempDir) }
    }

    @Test
    fun endpointContextMustResolve() {
        TestModels.write(
            tempDir, "slice.model.yaml",
            """
            project: { name: demo }
            contexts: { demo: {} }
            endpoints:
              SubmitOrder:
                transport: rpc
                context: missing
                method: Submit
                path: /order
            """,
        )
        TestModels.assertModelError(
            ErrorCode.UNRESOLVED_REFERENCE, "slice.model.yaml", "endpoints.SubmitOrder.context",
        ) { TestModels.loadDir(tempDir) }
    }

    @Test
    fun eventEndpointRequiresContext() {
        TestModels.write(
            tempDir, "slice.model.yaml",
            """
            project: { name: demo }
            contexts: { demo: {} }
            aggregates:
              Order:
                context: demo
                table: orders
                fields:
                  id: { type: uuid }
            events:
              OrderPaid:
                kind: domain
                aggregate: Order
            endpoints:
              OrderPaidSubscription:
                transport: event
                event: demo.order.paid
            """,
        )
        TestModels.assertModelError(
            ErrorCode.MODEL_SHAPE, "slice.model.yaml", "endpoints.OrderPaidSubscription.context",
        ) { TestModels.loadDir(tempDir) }
    }

    @Test
    fun eventEndpointWithExplicitContextKeepsIt() {
        TestModels.write(
            tempDir, "slice.model.yaml",
            """
            project: { name: demo }
            contexts:
              demo: {}
              other: {}
            aggregates:
              Order:
                context: demo
                table: orders
                fields:
                  id: { type: uuid }
            events:
              OrderPaid:
                kind: domain
                aggregate: Order
            endpoints:
              OrderPaidSubscription:
                transport: event
                context: other
                event: demo.order.paid
            """,
        )
        val endpoint = TestModels.loadDir(tempDir).endpoints.getValue("OrderPaidSubscription")
        assertEquals("other", endpoint.context)
    }

    @Test
    fun pagingIsAcceptedOnQuery() {
        TestModels.write(
            tempDir, "slice.model.yaml",
            """
            project: { name: demo }
            contexts: { demo: {} }
            operations:
              PageOrders:
                kind: query
                context: demo
                paging: true
            """,
        )
        assertEquals(true, TestModels.loadDir(tempDir).operations.getValue("PageOrders").paging)
    }

    @Test
    fun pagingIsRejectedOnCommand() {
        TestModels.write(
            tempDir, "slice.model.yaml",
            """
            project: { name: demo }
            contexts: { demo: {} }
            operations:
              SubmitOrder:
                kind: command
                context: demo
                paging: true
            """,
        )
        TestModels.assertModelError(
            ErrorCode.MODEL_SHAPE, "slice.model.yaml", "operations.SubmitOrder.paging",
        ) { TestModels.loadDir(tempDir) }
    }
}
