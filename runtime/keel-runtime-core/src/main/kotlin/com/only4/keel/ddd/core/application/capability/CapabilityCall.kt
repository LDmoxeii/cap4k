package com.only4.keel.ddd.core.application.capability

/**
 * A call to a capability owned outside the current bounded context.
 */
interface CapabilityCall<RESULT : Any>
