package com.only4.keel.ddd.core

import com.only4.keel.ddd.core.domain.id.IdentifierGenerator
import org.springframework.context.ApplicationContext

/**
 * 中介者配置
 *
 * @author LD_moxeii
 * @date 2025/07/22
 */
object MediatorSupport {
    private val iocSlot = ProviderSlot<ApplicationContext>("ioc", "keel-runtime-core-starter")
    private val identifierSlot = ProviderSlot<IdentifierGenerator>("identifiers", "keel-runtime-core-starter")

    val ioc: ApplicationContext
        get() = iocSlot.get()

    val identifiers: IdentifierGenerator
        get() = identifierSlot.get()

    fun configure(applicationContext: ApplicationContext) {
        iocSlot.configure(applicationContext)
    }

    fun release(applicationContext: ApplicationContext) {
        iocSlot.release(applicationContext)
    }

    fun configure(identifierGenerator: IdentifierGenerator) {
        identifierSlot.configure(identifierGenerator)
    }

    fun release(identifierGenerator: IdentifierGenerator) {
        identifierSlot.release(identifierGenerator)
    }
}
