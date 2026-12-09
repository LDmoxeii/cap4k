@file:Suppress("EXTENSION_SHADOWED_BY_MEMBER")

package com.only4.keel.ddd.core.domain.repo.impl.lifecycle

fun TestEntityWithMemberAndBehaviorHooks.onCreate() {
    behaviorCreateCallCount++
}
