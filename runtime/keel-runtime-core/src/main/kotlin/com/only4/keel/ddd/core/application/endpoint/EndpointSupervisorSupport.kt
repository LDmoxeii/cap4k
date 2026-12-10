package com.only4.keel.ddd.core.application.endpoint

import com.only4.keel.ddd.core.ProviderSlot

object EndpointSupervisorSupport {
    private val slot = ProviderSlot<EndpointSupervisor>("endpoints", "keel-runtime-core-starter")

    val instance: EndpointSupervisor get() = slot.get()
    fun configure(supervisor: EndpointSupervisor) = slot.configure(supervisor)
    fun release(supervisor: EndpointSupervisor) = slot.release(supervisor)
}
