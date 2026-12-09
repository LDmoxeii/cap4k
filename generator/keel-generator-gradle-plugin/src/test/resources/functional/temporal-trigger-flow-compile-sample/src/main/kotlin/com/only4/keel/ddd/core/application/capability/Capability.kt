package com.only4.keel.ddd.core.application.capability

interface CapabilityCall<R : Any>

interface CapabilitySupervisor {
    fun <R : Any> call(capability: CapabilityCall<R>): R
}
