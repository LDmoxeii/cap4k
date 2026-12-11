package com.only4.keel.plugin.pipeline.source.model

import com.only4.keel.model.loader.AggregateSpec
import com.only4.keel.model.loader.FieldSpec
import com.only4.keel.model.loader.FieldType
import com.only4.keel.model.loader.KeelModel
import com.only4.keel.model.loader.TypeKind
import com.only4.keel.plugin.pipeline.api.DbColumnSnapshot
import com.only4.keel.plugin.pipeline.api.DbSchemaSnapshot
import com.only4.keel.plugin.pipeline.api.DbTableSnapshot
import com.only4.keel.plugin.pipeline.api.UniqueConstraintModel
import java.util.Locale

/**
 * 聚合 → 表快照。列类型、主键、唯一约束、外键与受管策略都只从模型读取。
 *
 * 这是模型驱动生成的桥：下游 `DefaultCanonicalAssembler` 仍按表快照推导实体、Schema 与仓储。
 * 索引（`aggregates.*.indexes`）不在表快照形状里，实体生成不消费；DDL 视图单独从模型渲染。
 */
object ModelSchemaProjection {

    fun project(model: KeelModel): DbSchemaSnapshot = DbSchemaSnapshot(
        id = "model",
        tables = model.aggregates.values.map { aggregate -> table(model, aggregate) },
    )

    private fun table(model: KeelModel, aggregate: AggregateSpec): DbTableSnapshot {
        val tableName = aggregate.table
            ?: throw IllegalArgumentException("aggregate ${aggregate.name} is missing its table name")
        val columns = aggregate.fields.values.map { field -> column(model, aggregate, field) }
        val primaryKey = aggregate.fields.values
            .filter { it.name == "id" }
            .map { physicalName(it) }
        require(primaryKey.size == 1) {
            "aggregate ${aggregate.name} must declare exactly one id column; actual ${primaryKey.size}"
        }
        return DbTableSnapshot(
            tableName = tableName,
            comment = aggregate.description.orEmpty(),
            columns = columns,
            primaryKey = primaryKey,
            uniqueConstraints = aggregate.unique.map { unique ->
                UniqueConstraintModel(
                    physicalName = unique.name
                        ?: "uk_${tableName}_${unique.columns.joinToString("_")}".lowercase(Locale.ROOT),
                    columns = unique.columns,
                )
            },
        )
    }

    private fun column(model: KeelModel, aggregate: AggregateSpec, field: FieldSpec): DbColumnSnapshot {
        val type = scalar(model, field, aggregate)
        val comment = when {
            field.managed != null -> "@Managed=${field.managed}"
            field.references != null -> "@RefAggregate=${field.references}"
            else -> field.description.orEmpty()
        }
        return DbColumnSnapshot(
            name = physicalName(field),
            dbType = type.dbType,
            kotlinType = type.kotlinType,
            nullable = !field.required,
            defaultValue = field.defaultValue,
            comment = comment,
            isPrimaryKey = field.name == "id",
            typeBinding = type.typeBinding,
            refAggregate = field.references,
            managedPolicyKey = field.managed,
            jdbcType = type.jdbcType,
            columnSize = type.columnSize,
        )
    }

    private fun physicalName(field: FieldSpec): String =
        field.column
            ?: field.name.replace(Regex("([a-z0-9])([A-Z])"), "$1_$2").lowercase(Locale.ROOT)

    private data class ScalarShape(
        val dbType: String,
        val kotlinType: String,
        val typeBinding: String? = null,
        val columnSize: Int? = null,
        val jdbcType: Int? = null,
    )

    private fun scalar(model: KeelModel, field: FieldSpec, aggregate: AggregateSpec): ScalarShape {
        val type = field.type
        if (type is FieldType.ListOf || type is FieldType.MapOf) {
            throw IllegalArgumentException(
                "aggregate ${aggregate.name} field ${field.name}: containers are not physical columns",
            )
        }
        val named = (type as FieldType.Named).name
        return when (named) {
            "uuid" -> ScalarShape("VARCHAR", "String", null, 36, 12)
            "string" -> ScalarShape("VARCHAR", "String", null, field.max ?: 255, 12)
            "text" -> ScalarShape("VARCHAR", "String", null, field.max ?: 4000, 12)
            "int" -> ScalarShape("INTEGER", "Int", null, null, 4)
            "long" -> ScalarShape("BIGINT", "Long", null, null, -5)
            "boolean" -> ScalarShape("BOOLEAN", "Boolean", null, null, 16)
            "decimal" -> ScalarShape(
                "DECIMAL(${field.precision ?: 18},${field.scale ?: 2})",
                "java.math.BigDecimal",
                null,
                null,
                3,
            )
            "date" -> ScalarShape("DATE", "java.time.LocalDate", null, null, 91)
            "datetime" -> ScalarShape("TIMESTAMP", "java.time.LocalDateTime", null, null, 93)
            "json" -> ScalarShape("VARCHAR", "String", "json", field.max ?: 1_000_000, 12)
            else -> declaredType(model, named, field, aggregate)
        }
    }

    private fun declaredType(
        model: KeelModel,
        name: String,
        field: FieldSpec,
        aggregate: AggregateSpec,
    ): ScalarShape {
        val declared = model.types[name]
            ?: throw IllegalArgumentException(
                "aggregate ${aggregate.name} field ${field.name}: unknown type $name",
            )
        return when (declared.kind) {
            TypeKind.ENUM -> when (declared.storage) {
                com.only4.keel.model.loader.EnumStorage.INT ->
                    ScalarShape("INTEGER", name, name, null, 4)
                com.only4.keel.model.loader.EnumStorage.STRING ->
                    ScalarShape("VARCHAR", name, name, 30, 12)
            }
            TypeKind.VALUE_OBJECT -> ScalarShape("VARCHAR", name, name, 4000, 12)
            TypeKind.READ_MODEL -> throw IllegalArgumentException(
                "aggregate ${aggregate.name} field ${field.name}: read-model $name is not a physical column",
            )
        }
    }
}
