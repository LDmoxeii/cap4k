package com.only4.keel.plugin.pipeline.config

import com.fasterxml.jackson.databind.JsonNode

internal fun JsonNode.typeName(): String = when {
    isObject -> "映射"
    isArray -> "数组"
    isTextual -> "字符串"
    isBoolean -> "布尔"
    isIntegralNumber || isFloatingPointNumber -> "数字"
    isNull -> "空值"
    else -> nodeType.name
}

internal fun JsonNode.requireObject(path: String): JsonNode {
    if (!isObject) {
        throw KeelConfigException(path, "期望 映射；实际 ${typeName()}")
    }
    return this
}

internal fun JsonNode.requireArray(path: String): JsonNode {
    if (!isArray) {
        throw KeelConfigException(path, "期望 数组；实际 ${typeName()}")
    }
    return this
}

internal fun JsonNode.requireText(path: String): String {
    if (!isTextual) {
        throw KeelConfigException(path, "期望 字符串；实际 ${typeName()}")
    }
    return textValue()
}

internal fun JsonNode.requireTextOrNull(path: String): String? =
    if (isNull) null else requireText(path)

internal fun JsonNode.requireBoolean(path: String): Boolean {
    if (!isBoolean) {
        throw KeelConfigException(path, "期望 布尔；实际 ${typeName()}")
    }
    return booleanValue()
}

internal fun JsonNode.requireTextList(path: String): List<String> {
    requireArray(path)
    return mapIndexed { index, item ->
        val value = item.requireText("$path[$index]")
        if (value.isBlank()) {
            throw KeelConfigException("$path[$index]", "期望 非空字符串；实际 空白")
        }
        value
    }
}

internal fun JsonNode.fieldOrNull(name: String): JsonNode? =
    get(name)?.takeUnless(JsonNode::isNull)

internal fun JsonNode.rejectUnknownKeys(path: String, allowed: Set<String>) {
    val unknown = fieldNames().asSequence().filter { it !in allowed }.toList().sorted()
    if (unknown.isNotEmpty()) {
        val prefix = if (path.isBlank()) "" else "$path."
        throw KeelConfigException(
            "$prefix${unknown.first()}",
            "期望 已声明键 ${allowed.sorted().joinToString(", ")}；实际 未知键 ${unknown.joinToString(", ")}",
        )
    }
}
