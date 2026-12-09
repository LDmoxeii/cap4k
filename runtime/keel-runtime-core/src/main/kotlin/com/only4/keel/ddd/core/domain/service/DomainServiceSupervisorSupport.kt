package com.only4.keel.ddd.core.domain.service

import com.only4.keel.ddd.core.ProviderSlot

/**
 * 领域服务管理
 *
 * @author LD_moxeii
 * @date 2025/07/20
 */
object DomainServiceSupervisorSupport {
    private val slot = ProviderSlot<DomainServiceSupervisor>("services", "keel-runtime-core-starter")

    val instance: DomainServiceSupervisor
        get() = slot.get()

    fun configure(domainServiceSupervisor: DomainServiceSupervisor) {
        slot.configure(domainServiceSupervisor)
    }

    fun release(domainServiceSupervisor: DomainServiceSupervisor) {
        slot.release(domainServiceSupervisor)
    }
}
