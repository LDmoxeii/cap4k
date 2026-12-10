package com.only4.keel.ddd.core.domain.aggregate

import com.only4.keel.ddd.core.ProviderSlot

/**
 * 聚合工厂管理器配置
 *
 * @author LD_moxeii
 * @date 2025/07/20
 */
object AggregateFactorySupervisorSupport {
    private val slot = ProviderSlot<AggregateFactorySupervisor>("factories", "keel-runtime-jpa-starter")

    val instance: AggregateFactorySupervisor
        get() = slot.get()

    fun configure(aggregateFactorySupervisor: AggregateFactorySupervisor) {
        slot.configure(aggregateFactorySupervisor)
    }

    fun release(aggregateFactorySupervisor: AggregateFactorySupervisor) {
        slot.release(aggregateFactorySupervisor)
    }
}
