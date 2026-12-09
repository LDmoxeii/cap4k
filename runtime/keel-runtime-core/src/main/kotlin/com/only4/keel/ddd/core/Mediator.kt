package com.only4.keel.ddd.core

import com.only4.keel.ddd.core.application.capability.CapabilitySupervisor
import com.only4.keel.ddd.core.application.command.CommandSupervisor
import com.only4.keel.ddd.core.application.event.IntegrationEventSupervisor
import com.only4.keel.ddd.core.application.endpoint.EndpointSupervisor
import com.only4.keel.ddd.core.application.query.QuerySupervisor
import com.only4.keel.ddd.core.domain.aggregate.AggregateFactorySupervisor
import com.only4.keel.ddd.core.domain.id.IdentifierGenerator
import com.only4.keel.ddd.core.domain.repo.RepositorySupervisor
import com.only4.keel.ddd.core.domain.service.DomainServiceSupervisor
import org.springframework.context.ApplicationContext

/**
 * 中介者
 *
 * @author LD_moxeii
 * @date 2025/07/22
 */
class Mediator private constructor() {
    companion object {
        @JvmStatic
        val ioc: ApplicationContext
            get() = MediatorSupport.ioc

        @JvmStatic
        @get:JvmName("getIdentifierGenerator")
        val identifiers: IdentifierGenerator
            get() = MediatorSupport.identifiers

        @JvmStatic
        val factories: AggregateFactorySupervisor
            get() = AggregateFactorySupervisor.instance

        @JvmStatic
        val repositories: RepositorySupervisor
            get() = RepositorySupervisor.instance

        @JvmStatic
        val services: DomainServiceSupervisor
            get() = DomainServiceSupervisor.instance

        @JvmStatic
        val events: IntegrationEventSupervisor
            get() = IntegrationEventSupervisor.instance

        @JvmStatic
        val commands: CommandSupervisor
            get() = CommandSupervisor.instance

        @JvmStatic
        val queries: QuerySupervisor
            get() = QuerySupervisor.instance

        @JvmStatic
        val capabilities: CapabilitySupervisor
            get() = CapabilitySupervisor.instance

        @JvmStatic
        val endpoints: EndpointSupervisor
            get() = EndpointSupervisor.instance

    }
}
