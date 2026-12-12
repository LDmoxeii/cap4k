package com.only4.keel.plugin.pipeline.source.model

import com.only4.keel.model.loader.FieldType

internal fun modelValueTypeExpression(type: FieldType): String = when (type) {
    is FieldType.Named -> when (type.name) {
        "uuid", "string", "text" -> "String"
        "json" -> "com.fasterxml.jackson.databind.JsonNode"
        "int" -> "Int"
        "long" -> "Long"
        "boolean" -> "Boolean"
        "decimal" -> "java.math.BigDecimal"
        "date" -> "java.time.LocalDate"
        "datetime" -> "java.time.LocalDateTime"
        else -> type.name
    }
    is FieldType.ListOf -> "List<${modelValueTypeExpression(type.element)}>"
    is FieldType.MapOf -> "Map<${modelValueTypeExpression(type.key)}, ${modelValueTypeExpression(type.value)}>"
    is FieldType.AggregateId -> type.text
}

internal fun String.withModelNullability(required: Boolean): String = if (required) this else "$this?"
