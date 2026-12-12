package com.only4.keel.model.loader

/**
 * 解析后的字段类型。容器只允许一层，元素与键值都是标量或 `types` 逻辑名。
 */
sealed interface FieldType {

    val text: String

    data class Named(val name: String) : FieldType {
        override val text: String get() = name
    }

    data class AggregateId(val aggregate: String) : FieldType {
        override val text: String get() = "id<$aggregate>"
    }

    data class ListOf(val element: FieldType) : FieldType {
        override val text: String get() = "list<${element.text}>"
    }

    data class MapOf(val key: FieldType, val value: FieldType) : FieldType {
        override val text: String get() = "map<${key.text},${value.text}>"
    }
}

internal object FieldTypeParser {

    val SCALARS: Set<String> = setOf(
        "uuid", "string", "text", "int", "long", "boolean", "decimal", "date", "datetime", "json",
    )

    fun parse(raw: String): FieldType {
        val text = raw.trim()
        require(text.isNotEmpty()) { "类型不能为空" }
        return when {
            text.startsWith("id<") -> {
                require(text.endsWith(">")) { "聚合 ID 类型缺少 `>`：$raw" }
                FieldType.AggregateId(atomic(text.substring(3, text.length - 1), raw).name)
            }

            text.startsWith("list<") -> {
                require(text.endsWith(">")) { "容器类型缺少 `>`：$raw" }
                FieldType.ListOf(atomic(text.substring(5, text.length - 1), raw))
            }

            text.startsWith("map<") -> {
                require(text.endsWith(">")) { "容器类型缺少 `>`：$raw" }
                val inner = text.substring(4, text.length - 1)
                val comma = inner.indexOf(',')
                require(comma >= 0 && inner.indexOf(',', comma + 1) < 0) {
                    "`map` 必须恰有一个逗号分隔键与值：$raw"
                }
                FieldType.MapOf(
                    atomic(inner.substring(0, comma), raw),
                    atomic(inner.substring(comma + 1), raw),
                )
            }

            else -> atomic(text, raw)
        }
    }

    private fun atomic(raw: String, whole: String): FieldType.Named {
        val name = raw.trim()
        require(name.isNotEmpty()) { "容器内类型不能为空：$whole" }
        require('<' !in name && '>' !in name && ',' !in name) {
            "只允许一层容器，不允许嵌套：$whole"
        }
        return FieldType.Named(name)
    }
}
