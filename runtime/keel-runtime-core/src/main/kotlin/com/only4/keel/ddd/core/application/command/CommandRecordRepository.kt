package com.only4.keel.ddd.core.application.command

interface CommandRecordRepository {
    fun create(): CommandRecord
    fun save(commandRecord: CommandRecord)
}
