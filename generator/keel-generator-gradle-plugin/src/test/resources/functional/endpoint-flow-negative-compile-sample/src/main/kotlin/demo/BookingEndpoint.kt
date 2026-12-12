package demo

import com.only4.keel.contract.EndpointRequest
import com.only4.keel.ddd.core.Mediator
import com.only4.keel.ddd.core.application.endpoint.EndpointHandler

object CreateBookingEndpoint {
    data class Request(val customerId: Long) : EndpointRequest<Response>
    data class Response(val bookingId: Long)
}

class LocalCreateBookingHandler : EndpointHandler<CreateBookingEndpoint.Request, CreateBookingEndpoint.Response> {
    override fun handle(request: CreateBookingEndpoint.Request) = CreateBookingEndpoint.Response(request.customerId)
}

fun dispatchLocally(customerId: Long): CreateBookingEndpoint.Response =
    Mediator.endpoints.send(CreateBookingEndpoint.Request(customerId))
