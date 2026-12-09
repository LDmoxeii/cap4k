package com.only4.keel.ddd.core.application.command

interface Command<R : Any>

interface CommandSupervisor {
    fun <R : Any> send(command: Command<R>): R
}
