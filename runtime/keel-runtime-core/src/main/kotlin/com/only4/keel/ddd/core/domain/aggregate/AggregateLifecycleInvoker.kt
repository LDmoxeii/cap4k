package com.only4.keel.ddd.core.domain.aggregate

/** Optional, convention-based aggregate-root lifecycle callbacks. */
interface AggregateLifecycleInvoker {
    fun onCreate(root: Any)

    fun onDeleted(root: Any)
}
