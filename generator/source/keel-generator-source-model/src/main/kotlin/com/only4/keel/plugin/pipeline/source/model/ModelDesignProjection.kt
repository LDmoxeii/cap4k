package com.only4.keel.plugin.pipeline.source.model

import com.only4.keel.model.loader.EventKind
import com.only4.keel.model.loader.FieldType
import com.only4.keel.model.loader.KeelModel
import com.only4.keel.model.loader.OperationKind
import com.only4.keel.model.loader.Transport
import com.only4.keel.model.loader.TypeKind
import com.only4.keel.model.loader.ValueFieldSpec
import com.only4.keel.plugin.pipeline.api.ArtifactSelectionModel
import com.only4.keel.plugin.pipeline.api.DesignSpecEntry
import com.only4.keel.plugin.pipeline.api.DesignSpecSnapshot
import com.only4.keel.plugin.pipeline.api.SemanticFieldSnapshot

/**
 * 操作、入口与事件 → 设计条目。
 *
 * 包名取 `context`（生成落点）；事件取所属聚合的 `context`。聚合归属只用于事件，
 * 操作与入口都不声明聚合（D22 / D21）。`list<ReadModel>` 展平成 `items: List<Item>` + `items[].*`，
 * 与现有模板的嵌套结构一致。入口不绑定 operation：模型只描述入口的契约形状。
 */
object ModelDesignProjection {

    fun project(model: KeelModel): DesignSpecSnapshot = DesignSpecSnapshot(
        id = "model",
        entries = model.operations.values
            .sortedBy { it.name }
            .map { operation ->
                DesignSpecEntry(
                    tag = operation.kind.wire,
                    packageName = operation.context,
                    name = operation.name,
                    description = operation.description.orEmpty(),
                    aggregates = emptyList(),
                    artifacts = artifacts(operation.kind, operation.paging),
                    fields = valueFields(model, operation.input),
                    resultFields = valueFields(model, operation.output),
                )
            } + model.endpoints.values
            .sortedBy { it.name }
            .map { endpoint ->
                val entryContext = endpointContext(model, endpoint.name)
                DesignSpecEntry(
                    tag = "endpoint",
                    packageName = entryContext,
                    name = endpointEntryName(endpoint.name),
                    description = endpoint.description.orEmpty(),
                    aggregates = emptyList(),
                    artifacts = if (endpoint.transport == Transport.EVENT) {
                        listOf(ArtifactSelectionModel("endpoint"))
                    } else {
                        listOf(
                            ArtifactSelectionModel("endpoint"),
                            ArtifactSelectionModel("endpoint-handler"),
                        )
                    },
                    fields = valueFields(model, endpoint.input),
                    resultFields = valueFields(model, endpoint.output),
                )
            } + model.events.values
            .sortedBy { it.name }
            .map { event ->
                DesignSpecEntry(
                    tag = if (event.kind == EventKind.DOMAIN) "domain_event" else "integration_event",
                    packageName = contextOf(model, event.aggregate),
                    name = event.name,
                    description = event.description.orEmpty(),
                    aggregates = listOf(event.aggregate),
                    artifacts = eventArtifacts(event.kind),
                    fields = valueFields(model, event.fields),
                    eventName = event.eventName ?: event.name,
                )
            },
    )

    private fun eventArtifacts(kind: EventKind): List<ArtifactSelectionModel> = when (kind) {
        EventKind.DOMAIN -> listOf(
            ArtifactSelectionModel("domain-event"),
            ArtifactSelectionModel("domain-subscriber"),
        )

        EventKind.INTEGRATION -> listOf(
            ArtifactSelectionModel("integration-event", "outbound"),
        )
    }

    private fun endpointEntryName(name: String): String =
        if (name.endsWith("Endpoint")) name else "${name}Endpoint"

    /**
     * 入口落点。
     *
     * http / rpc 由 loader 强制要求 `context`。事件入口订阅的可能是不属于本模型的集成事件
     * （D24：`events` 只存我们发布出去的事实），因此显式 `context` 优先，缺省时取唯一上下文；
     * 多上下文项目必须显式声明，避免把入口放进错误的包。
     */
    private fun endpointContext(model: KeelModel, name: String): String {
        val endpoint = model.endpoints.getValue(name)
        endpoint.context?.let { return it }
        require(endpoint.transport == Transport.EVENT) {
            "endpoint $name requires an explicit context"
        }
        return model.contexts.keys.singleOrNull()
            ?: throw IllegalArgumentException(
                "event endpoint $name must declare context when the model has " +
                    "${model.contexts.size} contexts",
            )
    }

    private fun contextOf(model: KeelModel, aggregate: String): String =
        model.aggregates[aggregate]?.context
            ?: throw IllegalArgumentException("event aggregate $aggregate has no context")

    private fun artifacts(kind: OperationKind): List<ArtifactSelectionModel> = when (kind) {
        OperationKind.COMMAND -> listOf(
            ArtifactSelectionModel("command"),
            ArtifactSelectionModel("command-handler"),
        )
        OperationKind.QUERY -> emptyList()
        OperationKind.CAPABILITY -> listOf(
            ArtifactSelectionModel("capability"),
            ArtifactSelectionModel("capability-handler"),
        )
    }

    private fun artifacts(kind: OperationKind, paging: Boolean): List<ArtifactSelectionModel> = when (kind) {
        OperationKind.QUERY -> listOf(
            ArtifactSelectionModel("query", if (paging) "page" else ""),
            ArtifactSelectionModel("query-handler"),
        )

        else -> artifacts(kind)
    }

    private fun valueFields(
        model: KeelModel,
        fields: Map<String, ValueFieldSpec>,
    ): List<SemanticFieldSnapshot> = fields.values.flatMap { field ->
        val readModel = readModelElement(model, field.type)
        if (readModel != null) {
            listOf(
                SemanticFieldSnapshot(
                    name = field.name,
                    typeExpression = "List<Item>",
                    sourcePath = field.name,
                    description = field.description,
                ),
            ) + readModel.fields.values.flatMap { nested ->
                valueFields(model, mapOf(nested.name to nested)).map { snapshot ->
                    snapshot.copy(
                        name = "${field.name}[].${snapshot.name}",
                        sourcePath = "${field.name}[].${snapshot.sourcePath}",
                    )
                }
            }
        } else {
            listOf(
                SemanticFieldSnapshot(
                    name = field.name,
                    typeExpression = expression(model, field.type),
                    sourcePath = field.name,
                    description = field.description,
                ),
            )
        }
    }

    private fun readModelElement(model: KeelModel, type: FieldType) =
        ((type as? FieldType.ListOf)?.element as? FieldType.Named)
            ?.let { named -> model.types[named.name]?.takeIf { it.kind == TypeKind.READ_MODEL } }

    private fun expression(model: KeelModel, type: FieldType): String = when (type) {
        is FieldType.Named -> scalar(type.name) ?: type.name
        is FieldType.ListOf -> "List<${expression(model, type.element)}>"
        is FieldType.MapOf -> "Map<${expression(model, type.key)}, ${expression(model, type.value)}>"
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
