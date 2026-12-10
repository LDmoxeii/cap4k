package com.only4.keel.ddd.core.domain.repo.impl.lifecycle

fun TestEntityWithBehaviorHooks.onCreate() {
    onCreateCallCount++
}

fun TestEntityWithBehaviorHooks.onDeleted() {
    onDeletedCallCount++
}
