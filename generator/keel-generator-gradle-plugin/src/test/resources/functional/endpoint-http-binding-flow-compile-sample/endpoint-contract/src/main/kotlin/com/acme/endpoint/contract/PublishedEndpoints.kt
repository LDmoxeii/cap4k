package com.acme.endpoint.contract

import com.only4.keel.contract.EndpointRequest
import jakarta.validation.constraints.NotBlank

object CreateBookingEndpoint {
    const val OPERATION_NAME: String = "booking.create"

    data class Request(
        @field:NotBlank
        val customerName: String,
    ) : EndpointRequest<Response>

    data class Response(
        val bookingId: String,
    )
}

object GetResourceEndpoint {
    const val OPERATION_NAME: String = "resource.get"

    data class Request(
        val sourceName: String,
    ) : EndpointRequest<Response>

    data class Response(
        val url: String,
    )
}
