package com.only4.keel.plugin.pipeline.source.model

import com.only4.keel.model.loader.FieldType
import com.only4.keel.model.loader.KeelModel
import com.only4.keel.model.loader.TypeKind
import com.only4.keel.model.loader.TypeSpec
import com.only4.keel.model.loader.ValueFieldSpec
import com.only4.keel.plugin.pipeline.api.ArtifactLayoutResolver
import com.only4.keel.plugin.pipeline.api.EnumDeclarationSnapshot
import com.only4.keel.plugin.pipeline.api.EnumItemSnapshot
import com.only4.keel.plugin.pipeline.api.ProjectConfig
import com.only4.keel.plugin.pipeline.api.SemanticFieldSnapshot
import com.only4.keel.plugin.pipeline.api.ValueObjectDeclarationSnapshot

/**
 * `types.*` → 枚举 / 值对象声明快照。
 *
 * 模型里的类型是全局声明，不带 `context`：枚举落在 `artifactLayout.aggregateSharedEnum` 的默认包，
 * 值对象落在同一个共享包根（不带 `enums` 后缀）。`read-model` 不产独立产物，由
 * [ModelDesignProjection] 在使用处展开。
 */
object ModelTypeProjection {

    fun enums(model: KeelModel): List<EnumDeclarationSnapshot> =
        model.types.values
            .filter { it.kind == TypeKind.ENUM }
            .sortedBy { it.name }
            .map { type -> enumDeclaration(type) }

    fun valueObjects(model: KeelModel, config: ProjectConfig): List<ValueObjectDeclarationSnapshot> {
        val packageName = sharedTypePackage(config)
        return model.types.values
            .filter { it.kind == TypeKind.VALUE_OBJECT }
            .sortedBy { it.name }
            .map { type -> valueObjectDeclaration(type, packageName) }
    }

    fun sharedTypePackage(config: ProjectConfig): String {
        val layout = config.artifactLayout.aggregateSharedEnum
        return ArtifactLayoutResolver.joinPackage(
            config.basePackage,
            layout.packageRoot,
            layout.defaultPackage,
        )
    }

    private fun enumDeclaration(type: TypeSpec): EnumDeclarationSnapshot = EnumDeclarationSnapshot(
        typeName = type.name,
        packageName = "",
        items = type.values.map { value ->
            EnumItemSnapshot(
                value = value.value,
                name = value.name,
                description = value.description.orEmpty(),
                sourcePath = "types.${type.name}.values.${value.name}",
            )
        },
        sourcePath = "types.${type.name}",
    )

    private fun valueObjectDeclaration(
        type: TypeSpec,
        packageName: String,
    ): ValueObjectDeclarationSnapshot = ValueObjectDeclarationSnapshot(
        name = type.name,
        packageName = packageName,
        fields = type.fields.values.map { field -> fieldSnapshot(type.name, field) },
        description = type.description,
    )

    private fun fieldSnapshot(owner: String, field: ValueFieldSpec): SemanticFieldSnapshot =
        SemanticFieldSnapshot(
            name = field.name,
            typeExpression = expression(field.type),
            sourcePath = "types.$owner.fields.${field.name}",
            description = field.description,
        )

    private fun expression(type: FieldType): String = when (type) {
        is FieldType.Named -> scalar(type.name) ?: type.name
        is FieldType.ListOf -> "List<${expression(type.element)}>"
        is FieldType.MapOf -> "Map<${expression(type.key)}, ${expression(type.value)}>"
    }

    private fun scalar(name: String): String? = when (name) {
        "uuid", "string", "text", "json" -> "String"
        "int" -> "Int"
        "long" -> "Long"
        "boolean" -> "Boolean"
        "decimal" -> "java.math.BigDecimal"
        "date" -> "java.time.LocalDate"
        "datetime" -> "java.time.LocalDateTime"
        else -> null
    }
}
