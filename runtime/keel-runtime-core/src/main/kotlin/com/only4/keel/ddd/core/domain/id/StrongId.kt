package com.only4.keel.ddd.core.domain.id

interface StrongId<out V : Any> {
    val value: V
}
