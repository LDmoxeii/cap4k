package com.only4.keel.ddd.core.application.command

import com.only4.keel.ddd.core.ProviderSlot

object CommandSupervisorSupport {
    private val slot = ProviderSlot<CommandSupervisor>("commands", "keel-runtime-core-starter")

    val instance: CommandSupervisor
        get() = slot.get()

    fun configure(supervisor: CommandSupervisor) {
        slot.configure(supervisor)
    }

    fun release(supervisor: CommandSupervisor) {
        slot.release(supervisor)
    }
}
