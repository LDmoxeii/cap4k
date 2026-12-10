package com.only4.keel.ddd.core.application.query

interface Query<R : Any>

interface QuerySupervisor {
    fun <R : Any> ask(query: Query<R>): R
}
