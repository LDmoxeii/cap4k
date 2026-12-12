package com.only4.keel.model.loader

enum class OnDelete(val wire: String) {
    CASCADE("cascade"),
    SET_NULL("set-null"),
    RESTRICT("restrict"),
    ;

    companion object {
        fun fromWire(value: String): OnDelete =
            entries.firstOrNull { it.wire == value }
                ?: throw IllegalArgumentException("未知 onDelete：$value")
    }
}

enum class OperationKind(val wire: String) {
    COMMAND("command"),
    QUERY("query"),
    CAPABILITY("capability"),
    ;

    companion object {
        fun fromWire(value: String): OperationKind =
            entries.firstOrNull { it.wire == value }
                ?: throw IllegalArgumentException("未知 operation kind：$value")
    }
}

enum class EventKind(val wire: String) {
    DOMAIN("domain"),
    INTEGRATION("integration"),
    ;

    companion object {
        fun fromWire(value: String): EventKind =
            entries.firstOrNull { it.wire == value }
                ?: throw IllegalArgumentException("未知 event kind：$value")
    }
}

enum class Transport(val wire: String) {
    HTTP("http"),
    RPC("rpc"),
    EVENT("event"),
    ;

    companion object {
        fun fromWire(value: String): Transport =
            entries.firstOrNull { it.wire == value }
                ?: throw IllegalArgumentException("未知 transport：$value")
    }
}

enum class TypeKind(val wire: String) {
    ENUM("enum"),
    VALUE_OBJECT("value-object"),
    READ_MODEL("read-model"),
    ;

    companion object {
        fun fromWire(value: String): TypeKind =
            entries.firstOrNull { it.wire == value }
                ?: throw IllegalArgumentException("未知 type kind：$value")
    }
}

enum class EnumStorage(val wire: String) {
    STRING("string"),
    INT("int"),
    ;

    companion object {
        fun fromWire(value: String): EnumStorage =
            entries.firstOrNull { it.wire == value }
                ?: throw IllegalArgumentException("未知 enum storage：$value")
    }
}

data class ProjectSpec(
    val name: String,
    val description: String? = null,
)

data class ContextSpec(
    val name: String,
    val description: String? = null,
)

/**
 * `aggregates.*.fields.*`：物理列形状。
 *
 * [max] 为 `null` 表示未显式声明，`string` 列按 255 处理；显式声明的值在规范化输出中保留。
 */
data class FieldSpec(
    val name: String,
    val type: FieldType,
    val required: Boolean = false,
    val max: Int? = null,
    val precision: Int? = null,
    val scale: Int? = null,
    val column: String? = null,
    val description: String? = null,
    val managed: String? = null,
    val references: String? = null,
    val onDelete: OnDelete = OnDelete.RESTRICT,
    val defaultValue: String? = null,
)

/**
 * 值字段：`operations.*.input|output`、`endpoints.*.input|output`、`events.*.fields`、`types.*.fields`。
 */
data class ValueFieldSpec(
    val name: String,
    val type: FieldType,
    val required: Boolean = false,
    val description: String? = null,
    val max: Int? = null,
    val precision: Int? = null,
    val scale: Int? = null,
    val sourceFile: String? = null,
)

data class UniqueSpec(
    val columns: List<String>,
    val name: String? = null,
)

data class IndexSpec(
    val columns: List<String>,
    val name: String? = null,
)

data class AggregateSpec(
    val name: String,
    val context: String? = null,
    val table: String? = null,
    val description: String? = null,
    val fields: Map<String, FieldSpec>,
    val unique: List<UniqueSpec> = emptyList(),
    val indexes: List<IndexSpec> = emptyList(),
)

data class OperationSpec(
    val name: String,
    val kind: OperationKind,
    val context: String,
    val description: String? = null,
    val paging: Boolean = false,
    val input: Map<String, ValueFieldSpec> = emptyMap(),
    val output: Map<String, ValueFieldSpec> = emptyMap(),
)

data class EventSpec(
    val name: String,
    val kind: EventKind,
    val aggregate: String,
    val eventName: String? = null,
    val description: String? = null,
    val fields: Map<String, ValueFieldSpec> = emptyMap(),
)

data class EndpointSpec(
    val name: String,
    val transport: Transport,
    /** http / rpc 入口的包落点；event 入口由订阅的事件的聚合推断，可为空。 */
    val context: String? = null,
    val method: String? = null,
    val path: String? = null,
    val event: String? = null,
    /** 模型里显式声明的契约标识；缺省时为 `null`。 */
    val operationId: String? = null,
    val description: String? = null,
    val input: Map<String, ValueFieldSpec> = emptyMap(),
    val output: Map<String, ValueFieldSpec> = emptyMap(),
) {
    /** 生效的契约标识：显式声明优先，否则按逻辑名派生。 */
    val resolvedOperationId: String get() = operationId ?: deriveOperationId(name)
}

/**
 * `operationId` 派生：大写字母前断词、`_` 与 `.` 转 `-`、全小写、连续 `-` 合并。
 */
fun deriveOperationId(logicalName: String): String {
    val builder = StringBuilder()
    logicalName.forEachIndexed { index, char ->
        when {
            char == '_' || char == '.' || char == '-' -> builder.append('-')
            char.isUpperCase() -> {
                if (index > 0 && !builder.endsWith("-")) builder.append('-')
                builder.append(char.lowercaseChar())
            }

            else -> builder.append(char.lowercaseChar())
        }
    }
    return builder.toString().replace(Regex("-+"), "-").trim('-')
}

data class EnumValueSpec(
    val name: String,
    val value: Int,
    val description: String? = null,
)

data class TypeSpec(
    val name: String,
    val kind: TypeKind,
    val storage: EnumStorage = EnumStorage.STRING,
    val values: List<EnumValueSpec> = emptyList(),
    val description: String? = null,
    val fields: Map<String, ValueFieldSpec> = emptyMap(),
)
