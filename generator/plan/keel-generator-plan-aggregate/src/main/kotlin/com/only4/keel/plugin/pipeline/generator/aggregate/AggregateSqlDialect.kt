package com.only4.keel.plugin.pipeline.generator.aggregate

import java.util.Locale

internal enum class AggregateSqlDialect {
    MYSQL,
    MARIADB,
    H2,
    POSTGRESQL,
}

internal object AggregateSqlDialectResolver {
    /** keel.yaml 的 `database.dialect`。 */
    fun resolveDialect(value: String): AggregateSqlDialect = when (value.trim().lowercase(Locale.ROOT)) {
        "mysql" -> AggregateSqlDialect.MYSQL
        "mariadb" -> AggregateSqlDialect.MARIADB
        "h2" -> AggregateSqlDialect.H2
        "postgresql" -> AggregateSqlDialect.POSTGRESQL
        else -> throw IllegalArgumentException("unsupported database dialect: $value")
    }
}
