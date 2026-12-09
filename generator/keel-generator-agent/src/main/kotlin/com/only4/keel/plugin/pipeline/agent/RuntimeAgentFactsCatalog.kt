package com.only4.keel.plugin.pipeline.agent

import com.only4.keel.plugin.pipeline.api.AgentRuntimeCapabilityFact
import com.only4.keel.plugin.pipeline.api.AgentRuntimeOwnership
import com.only4.keel.plugin.pipeline.api.AgentRuntimeProviderFact

object RuntimeAgentFactsCatalog {
    const val HTTP_PROVIDER_ID: String = "integration-event-transport.http"
    const val RABBITMQ_PROVIDER_ID: String = "integration-event-transport.rabbitmq"
    const val ROCKETMQ_PROVIDER_ID: String = "integration-event-transport.rocketmq"

    private const val INTEGRATION_EVENT_TRANSPORT_CAPABILITY_ID = "runtime.integration-event-transport"

    fun capabilities(): List<AgentRuntimeCapabilityFact> = listOf(
        capability(
            capabilityId = "runtime.core-dispatch",
            displayName = "Core Dispatch",
            implementationModule = "keel-runtime-core",
            starterModule = "keel-runtime-core-starter",
        ),
        capability(
            capabilityId = "runtime.endpoint-http-provider",
            displayName = "Endpoint HTTP Provider",
            implementationModule = "keel-runtime-endpoint-http",
            starterModule = "keel-runtime-endpoint-http-starter",
        ),
        endpointRpcCapability(
            capabilityId = "runtime.endpoint-rpc-provider",
            displayName = "Endpoint RPC Provider",
        ),
        endpointRpcCapability(
            capabilityId = "runtime.endpoint-rpc-consumer",
            displayName = "Endpoint RPC Consumer",
        ),
        capability(
            capabilityId = "runtime.identifier-allocation",
            displayName = "Identifier Allocation",
            implementationModule = "keel-runtime-core",
            starterModule = "keel-runtime-core-starter",
        ),
        capability(
            capabilityId = "runtime.local-domain-event",
            displayName = "Local Domain Event",
            implementationModule = "keel-runtime-core",
            starterModule = "keel-runtime-core-starter",
        ),
        capability(
            capabilityId = "runtime.jpa-persistence",
            displayName = "JPA Persistence",
            implementationModule = "keel-runtime-domain-repo-jpa",
            starterModule = "keel-runtime-jpa-starter",
        ),
        capability(
            capabilityId = "runtime.reliable-command",
            displayName = "Reliable Command",
            implementationModule = "keel-runtime-application-command-jpa",
            starterModule = "keel-runtime-command-jpa-starter",
        ),
        capability(
            capabilityId = "runtime.reliable-event",
            displayName = "Reliable Event",
            implementationModule = "keel-runtime-domain-event-jpa",
            starterModule = "keel-runtime-domain-event-jpa-starter",
        ),
        AgentRuntimeCapabilityFact(
            capabilityId = INTEGRATION_EVENT_TRANSPORT_CAPABILITY_ID,
            displayName = "Integration Event Transport",
            ownership = AgentRuntimeOwnership(contractModule = "keel-runtime-core"),
            providerIds = listOf(HTTP_PROVIDER_ID, RABBITMQ_PROVIDER_ID, ROCKETMQ_PROVIDER_ID),
        ),
    )

    fun providers(): List<AgentRuntimeProviderFact> = listOf(
        provider(
            providerId = HTTP_PROVIDER_ID,
            displayName = "HTTP Integration Event Transport",
            implementationModule = "keel-runtime-integration-event-http",
            starterModule = "keel-runtime-integration-event-http-starter",
        ),
        provider(
            providerId = RABBITMQ_PROVIDER_ID,
            displayName = "RabbitMQ Integration Event Transport",
            implementationModule = "keel-runtime-integration-event-rabbitmq",
            starterModule = "keel-runtime-integration-event-rabbitmq-starter",
        ),
        provider(
            providerId = ROCKETMQ_PROVIDER_ID,
            displayName = "RocketMQ Integration Event Transport",
            implementationModule = "keel-runtime-integration-event-rocketmq",
            starterModule = "keel-runtime-integration-event-rocketmq-starter",
        ),
    )

    private fun capability(
        capabilityId: String,
        displayName: String,
        implementationModule: String,
        starterModule: String,
    ) = AgentRuntimeCapabilityFact(
        capabilityId = capabilityId,
        displayName = displayName,
        ownership = AgentRuntimeOwnership(
            contractModule = implementationModule,
            implementationModule = implementationModule,
            starterModule = starterModule,
        ),
    )

    private fun endpointRpcCapability(
        capabilityId: String,
        displayName: String,
    ) = AgentRuntimeCapabilityFact(
        capabilityId = capabilityId,
        displayName = displayName,
        ownership = AgentRuntimeOwnership(
            contractModule = "keel-runtime-endpoint-rpc",
            implementationModule = "keel-runtime-endpoint-rpc-http",
            starterModule = "keel-runtime-endpoint-rpc-http-starter",
        ),
    )

    private fun provider(
        providerId: String,
        displayName: String,
        implementationModule: String,
        starterModule: String,
    ) = AgentRuntimeProviderFact(
        providerId = providerId,
        capabilityId = INTEGRATION_EVENT_TRANSPORT_CAPABILITY_ID,
        displayName = displayName,
        ownership = AgentRuntimeOwnership(
            contractModule = "keel-runtime-core",
            implementationModule = implementationModule,
            starterModule = starterModule,
        ),
    )
}