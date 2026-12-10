package com.only4.keel.model.view.ddl

import com.only4.keel.model.loader.AggregateSpec
import com.only4.keel.model.loader.EnumStorage
import com.only4.keel.model.loader.FieldSpec
import com.only4.keel.model.loader.FieldType
import com.only4.keel.model.loader.KeelModel
import com.only4.keel.model.loader.OnDelete
import com.only4.keel.model.loader.TypeKind

enum class SqlDialect { H2 }

data class DdlOptions(
    val dialect: SqlDialect = SqlDialect.H2,
)

/**
 * 完整模型 → `schema.sql`。单向不回流；只遍历 `aggregates`，`types` 仅作为列类型出现。
 */
object DdlRenderer {

    fun render(model: KeelModel, options: DdlOptions = DdlOptions()): String {
        require(options.dialect == SqlDialect.H2) {
            "本版本只支持 H2 方言；实际 ${options.dialect}"
        }
        val statements = mutableListOf<DdlStatement>()
        val tables = model.aggregates.values
            .map { tableName(it) to it }
            .sortedBy { it.first }

        for ((table, aggregate) in tables) {
            statements += DdlStatement(table, 0, createTable(table, aggregate, model))
        }
        for ((table, aggregate) in tables) {
            for (index in aggregate.indexes) {
                val columns = index.columns.map { columnName(aggregate, it) }
                val name = index.name ?: "idx_${table}_${columns.joinToString("_")}"
                statements += DdlStatement(
                    name, 1,
                    "CREATE INDEX $name ON $table (${columns.joinToString(", ")});",
                )
            }
        }
        for ((table, aggregate) in tables) {
            for (field in aggregate.fields.values) {
                val reference = field.references ?: continue
                val column = columnName(aggregate, field.name)
                val target = model.aggregates.getValue(reference)
                val targetTable = tableName(target)
                val targetId = columnName(target, "id")
                val name = "fk_${table}_$column"
                val onDelete = when (field.onDelete) {
                    OnDelete.CASCADE -> " ON DELETE CASCADE"
                    OnDelete.SET_NULL -> " ON DELETE SET NULL"
                    OnDelete.RESTRICT -> ""
                }
                statements += DdlStatement(
                    name, 2,
                    "ALTER TABLE $table ADD CONSTRAINT $name FOREIGN KEY ($column) " +
                        "REFERENCES $targetTable ($targetId)$onDelete;",
                )
            }
        }

        val ordered = statements
            .sortedWith(compareBy<DdlStatement> { it.phase }.thenBy { it.name })
            .map { it.sql }
        return ordered.joinToString("\n\n") + "\n"
    }

    private fun createTable(table: String, aggregate: AggregateSpec, model: KeelModel): String {
        val lines = mutableListOf<String>()
        for (field in aggregate.fields.values) {
            val column = columnName(aggregate, field.name)
            val nullability = if (field.name == "id" || field.required) "NOT NULL" else "NULL"
            val default = field.defaultValue?.let { " DEFAULT $it" } ?: ""
            lines += "  $column ${columnType(field, model)} $nullability$default"
        }
        lines += "  PRIMARY KEY (${columnName(aggregate, "id")})"
        for (unique in aggregate.unique) {
            val columns = unique.columns.map { columnName(aggregate, it) }
            val name = unique.name ?: "uk_${table}_${columns.joinToString("_")}"
            lines += "  CONSTRAINT $name UNIQUE (${columns.joinToString(", ")})"
        }
        return "CREATE TABLE IF NOT EXISTS $table (\n" + lines.joinToString(",\n") + "\n);"
    }

    private fun columnType(field: FieldSpec, model: KeelModel): String {
        val type = field.type
        check(type is FieldType.Named) { "物理列类型必须是标量或 types 逻辑名：${type.text}" }
        return when (val name = type.name) {
            "uuid" -> "varchar(36)"
            "string" -> "varchar(${field.max ?: 255})"
            "text" -> "varchar(4000)"
            "int" -> "int"
            "long" -> "bigint"
            "boolean" -> "boolean"
            "decimal" -> "numeric(${field.precision},${field.scale})"
            "date" -> "date"
            "datetime" -> "timestamp"
            "json" -> "varchar(1000000)"
            else -> {
                val declared = model.types.getValue(name)
                when (declared.kind) {
                    TypeKind.ENUM -> if (declared.storage == EnumStorage.INT) "int" else "varchar(32)"
                    TypeKind.VALUE_OBJECT -> "varchar(1000000)"
                    TypeKind.READ_MODEL -> error("read-model 不能作为物理列：$name")
                }
            }
        }
    }

    private fun tableName(aggregate: AggregateSpec): String = aggregate.table ?: snakeCase(aggregate.name)

    private fun columnName(aggregate: AggregateSpec, fieldName: String): String =
        aggregate.fields.getValue(fieldName).column ?: snakeCase(fieldName)

    /**
     * 大写字母前插入 `_` 并转小写；连续大写视为缩写（`ID` → `id`，`tenantId` → `tenant_id`）。
     */
    internal fun snakeCase(input: String): String {
        val builder = StringBuilder()
        input.forEachIndexed { index, char ->
            if (char.isUpperCase()) {
                val previous = input.getOrNull(index - 1)
                val next = input.getOrNull(index + 1)
                val boundary = index > 0 && previous != null &&
                    (previous.isLowerCase() || previous.isDigit() || (previous.isUpperCase() && next != null && next.isLowerCase()))
                if (boundary) builder.append('_')
                builder.append(char.lowercaseChar())
            } else {
                builder.append(char)
            }
        }
        return builder.toString()
    }

    private data class DdlStatement(val name: String, val phase: Int, val sql: String)
}
