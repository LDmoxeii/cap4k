package com.only4.keel.model.loader

import com.fasterxml.jackson.core.JsonParser
import com.fasterxml.jackson.databind.JsonNode
import com.fasterxml.jackson.databind.ObjectMapper
import com.fasterxml.jackson.databind.node.JsonNodeFactory
import com.fasterxml.jackson.dataformat.yaml.YAMLFactory
import com.only4.keel.model.schema.ModelSchema
import com.only4.keel.model.schema.ModelShapeException
import java.io.IOException
import java.nio.file.FileSystems
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.PathMatcher
import java.nio.file.Paths

/**
 * 按 `include` 读切片、装配、解析引用并规范化。
 */
object KeelModelLoader {

    private const val CONFIG_FILE = "keel.yaml"
    private const val DEFAULT_DIR = "model"
    private const val DEFAULT_INCLUDE = "*.model.yaml"
    private val MODEL_KEYS = setOf("dir", "include")

    private val MAP_KEYS = listOf("contexts", "aggregates", "operations", "events", "endpoints", "types")

    private val yamlMapper: ObjectMapper = ObjectMapper(YAMLFactory()).apply {
        enable(JsonParser.Feature.STRICT_DUPLICATE_DETECTION)
    }

    fun load(projectDir: Path): KeelModel = load(readConfig(projectDir), CONFIG_FILE)

    /**
     * 复用调用方已经读取并解析的 `keel.yaml` 树，只解释 `model:` 子树。
     */
    fun load(configTree: JsonNode, projectDir: Path): KeelModel =
        load(readConfigFromTree(configTree, projectDir), CONFIG_FILE)

    fun load(paths: ModelPaths): KeelModel = load(paths, "model")

    private fun load(paths: ModelPaths, origin: String): KeelModel {
        val files = discover(paths, origin)
        val sites = linkedMapOf<String, MutableList<Site>>()
        for (file in files) {
            val fileName = file.fileName.toString()
            val root = parseYaml(file, fileName)
            if (!root.isObject) {
                throw ModelException(
                    ErrorCode.MODEL_SHAPE, fileName, "",
                    "期望 模型顶层是映射；实际 ${root.nodeType}",
                )
            }
            validateSchema(root, fileName)
            collect(root, fileName, sites)
        }
        rejectDuplicates(sites)
        val assembled = assemble(sites)
        validateSchema(assembled, "assembled")
        return buildModel(assembled, sites, files)
    }

    // ---------------------------------------------------------------- 配置与发现

    private fun readConfig(projectDir: Path): ModelPaths {
        val configPath = projectDir.resolve(CONFIG_FILE)
        if (!Files.isRegularFile(configPath)) {
            throw ModelException(
                ErrorCode.CONFIG, CONFIG_FILE, "model",
                "期望 存在 $CONFIG_FILE；实际 未找到 $configPath",
            )
        }
        return readConfigFromTree(parseYaml(configPath, CONFIG_FILE), projectDir)
    }

    private fun readConfigFromTree(root: JsonNode, projectDir: Path): ModelPaths {
        if (!root.isObject) {
            throw ModelException(
                ErrorCode.CONFIG, CONFIG_FILE, "",
                "期望 $CONFIG_FILE 顶层是映射；实际 ${root.nodeType}",
            )
        }
        val model = root.get("model")
        if (model != null && !model.isNull) {
            if (!model.isObject) {
                throw ModelException(
                    ErrorCode.CONFIG, CONFIG_FILE, "model",
                    "期望 映射；实际 ${model.nodeType}",
                )
            }
            model.fieldNames().forEach { name ->
                if (name !in MODEL_KEYS) {
                    throw ModelException(
                        ErrorCode.CONFIG, CONFIG_FILE, "model.$name",
                        "期望 只使用 dir 与 include；实际 未知键 $name",
                    )
                }
            }
        }
        val dirText = if (model == null || model.isNull) {
            DEFAULT_DIR
        } else {
            val dirNode = model.get("dir")
            when {
                dirNode == null -> DEFAULT_DIR
                !dirNode.isTextual || dirNode.asText().isBlank() -> throw ModelException(
                    ErrorCode.CONFIG, CONFIG_FILE, "model.dir",
                    "期望 非空字符串；实际 $dirNode",
                )

                else -> requireProjectRelative(dirNode.asText(), "model.dir")
            }
        }
        val include = if (model == null || model.isNull) {
            listOf(DEFAULT_INCLUDE)
        } else {
            val includeNode = model.get("include")
            when {
                includeNode == null -> listOf(DEFAULT_INCLUDE)
                !includeNode.isArray -> throw ModelException(
                    ErrorCode.CONFIG, CONFIG_FILE, "model.include",
                    "期望 字符串数组；实际 ${includeNode.nodeType}",
                )

                else -> includeNode.map { item ->
                    if (!item.isTextual || item.asText().isBlank()) {
                        throw ModelException(
                            ErrorCode.CONFIG, CONFIG_FILE, "model.include",
                            "期望 非空字符串；实际 $item",
                        )
                    }
                    requireProjectRelative(item.asText(), "model.include")
                }
            }
        }
        val root = projectDir.toAbsolutePath().normalize()
        val dir = root.resolve(dirText).normalize()
        if (!dir.startsWith(root)) {
            throw ModelException(
                ErrorCode.CONFIG, CONFIG_FILE, "model.dir",
                "期望 目录位于项目内；实际 $dir",
            )
        }
        if (!Files.isDirectory(dir)) {
            throw ModelException(
                ErrorCode.CONFIG, CONFIG_FILE, "model.dir",
                "期望 目录存在；实际 $dir 不存在",
            )
        }
        return ModelPaths(dir, include)
    }

    private fun requireProjectRelative(raw: String, path: String): String {
        val value = raw.trim().replace('\\', '/')
        val escaped = value.startsWith("/") ||
            Regex("^[A-Za-z]:").containsMatchIn(value) ||
            value.split('/').any { it == ".." }
        if (escaped) {
            throw ModelException(
                ErrorCode.CONFIG, CONFIG_FILE, path,
                "期望 项目相对路径；实际 $raw",
            )
        }
        return value
    }

    private fun discover(paths: ModelPaths, origin: String): List<Path> {
        if (!Files.isDirectory(paths.dir)) {
            throw ModelException(
                ErrorCode.CONFIG, origin, "model.dir",
                "期望 目录存在；实际 ${paths.dir} 不存在",
            )
        }
        val matchers = paths.include.map { pattern ->
            try {
                FileSystems.getDefault().getPathMatcher("glob:$pattern")
            } catch (e: RuntimeException) {
                throw ModelException(
                    ErrorCode.CONFIG, origin, "model.include",
                    "期望 合法 glob；实际 $pattern", e,
                )
            }
        }
        val names = sortedSetOf<String>()
        Files.newDirectoryStream(paths.dir).use { stream ->
            for (entry in stream) {
                if (!Files.isRegularFile(entry)) continue
                val name = entry.fileName.toString()
                if (matchesAny(matchers, name)) names += name
            }
        }
        if (names.isEmpty()) {
            throw ModelException(
                ErrorCode.CONFIG, origin, "model.include",
                "期望 至少匹配到一个模型文件；实际 匹配到 0 个",
            )
        }
        return names.map { paths.dir.resolve(it) }
    }

    private fun matchesAny(matchers: List<PathMatcher>, fileName: String): Boolean {
        val path = Paths.get(fileName)
        return matchers.any { it.matches(path) }
    }

    // ---------------------------------------------------------------- 读取与装配

    private fun parseYaml(path: Path, fileName: String): JsonNode =
        try {
            yamlMapper.readTree(path.toFile()) ?: JsonNodeFactory.instance.nullNode()
        } catch (e: IOException) {
            throw ModelException(
                ErrorCode.MODEL_SHAPE, fileName, "",
                "期望 YAML 合法且同一映射内键唯一；实际 ${e.message}", e,
            )
        }

    private fun validateSchema(node: JsonNode, fileName: String) {
        try {
            ModelSchema.validate(node, fileName)
        } catch (e: ModelShapeException) {
            throw ModelException(ErrorCode.MODEL_SHAPE, e.file, e.path, e.detail, e)
        }
    }

    private fun collect(root: JsonNode, fileName: String, sites: MutableMap<String, MutableList<Site>>) {
        root.get("project")?.let { sites.getOrPut("project") { mutableListOf() } += Site(fileName, it) }
        for (key in MAP_KEYS) {
            val node = root.get(key) ?: continue
            node.fields().forEach { (name, value) ->
                sites.getOrPut("$key.$name") { mutableListOf() } += Site(fileName, value)
            }
        }
    }

    private fun rejectDuplicates(sites: Map<String, List<Site>>) {
        for (path in sites.keys.sorted()) {
            val definedIn = sites.getValue(path).map { it.file }.distinct().sorted()
            if (definedIn.size > 1) {
                throw ModelException(
                    ErrorCode.DUPLICATE_DEFINITION, definedIn[1], path,
                    "对象重复定义；期望 全模型只定义一次；实际 已在 ${definedIn[0]} 定义",
                )
            }
        }
    }

    private fun assemble(sites: Map<String, List<Site>>): JsonNode {
        val root = JsonNodeFactory.instance.objectNode()
        sites["project"]?.let { root.set<JsonNode>("project", it.single().node) }
        for (key in MAP_KEYS) {
            val prefix = "$key."
            val entries = sites.entries
                .filter { it.key.startsWith(prefix) }
                .associate { it.key.removePrefix(prefix) to it.value.single().node }
                .toSortedMap()
            if (entries.isEmpty()) continue
            val node = JsonNodeFactory.instance.objectNode()
            entries.forEach { (name, value) -> node.set<JsonNode>(name, value) }
            root.set<JsonNode>(key, node)
        }
        return root
    }

    // ---------------------------------------------------------------- 语义校验与 Spec

    private fun buildModel(
        assembled: JsonNode,
        sites: Map<String, List<Site>>,
        files: List<Path>,
    ): KeelModel {
        fun fileOf(path: String): String = sites[path]?.first()?.file ?: "assembled"

        val typesNode = assembled.get("types") ?: JsonNodeFactory.instance.objectNode()
        val typeNames = typesNode.sortedFieldNames()
        val typeKinds = typeNames.associateWith { TypeKind.fromWire(typesNode.get(it).get("kind").asText()) }

        val contexts = linkedMapOf<String, ContextSpec>()
        val contextsNode = assembled.get("contexts")
        for (name in contextsNode.sortedFieldNames()) {
            contexts[name] = ContextSpec(name, optionalText(contextsNode.get(name), "description"))
        }

        val projectNode = assembled.get("project")
        val projectName = projectNode?.get("name")?.asText()
        if (projectName.isNullOrBlank()) {
            throw ModelException(
                ErrorCode.MODEL_SHAPE, fileOf("project"), "project.name",
                "期望 存在 project.name；实际 ${if (projectNode == null) "缺少 project" else "未声明 name"}",
            )
        }
        val project = ProjectSpec(projectName, optionalText(projectNode!!, "description"))

        val aggregateNames = assembled.get("aggregates").sortedFieldNames()

        val aggregates = linkedMapOf<String, AggregateSpec>()
        val aggregatesNode = assembled.get("aggregates") ?: JsonNodeFactory.instance.objectNode()
        for (name in aggregateNames) {
            val node = aggregatesNode.get(name)
            val file = fileOf("aggregates.$name")
            val path = "aggregates.$name"
            val contextName = optionalText(node, "context")
            if (contextName != null && contextName !in contexts) {
                throw unresolved(file, "$path.context", "contexts", contextName, contexts.keys)
            }
            val fieldsNode = node.get("fields")
            if (!fieldsNode.has("id")) {
                throw ModelException(
                    ErrorCode.MODEL_SHAPE, file, "$path.fields",
                    "期望 包含 id 字段；实际 缺少 id",
                )
            }
            val fields = linkedMapOf<String, FieldSpec>()
            for (fieldName in fieldsNode.fieldNames().asSequence().toList()) {
                fields[fieldName] = buildField(
                    fieldName, fieldsNode.get(fieldName), "$path.fields.$fieldName", file, typeKinds,
                )
            }
            val idType = fields.getValue("id").type
            if (idType !is FieldType.Named || idType.name !in setOf("uuid", "long")) {
                throw ModelException(
                    ErrorCode.MODEL_SHAPE, file, "$path.fields.id.type",
                    "期望 uuid 或 long；实际 ${idType.text}",
                )
            }
            for (field in fields.values) {
                val reference = field.references ?: continue
                if (reference !in aggregateNames) {
                    throw unresolved(file, "$path.fields.${field.name}.references", "aggregates", reference, aggregateNames)
                }
            }
            val unique = node.get("unique")?.map { entry -> buildColumnEntry(entry, "$path.unique", file, fields.keys) }
                ?.map { UniqueSpec(it.columns, it.name) } ?: emptyList()
            val indexes = node.get("indexes")?.map { entry -> buildColumnEntry(entry, "$path.indexes", file, fields.keys) }
                ?.map { IndexSpec(it.columns, it.name) } ?: emptyList()
            aggregates[name] = AggregateSpec(
                name = name,
                context = contextName,
                table = optionalText(node, "table"),
                description = optionalText(node, "description"),
                fields = fields,
                unique = unique,
                indexes = indexes,
            )
        }

        val operations = linkedMapOf<String, OperationSpec>()
        val operationsNode = assembled.get("operations") ?: JsonNodeFactory.instance.objectNode()
        for (name in operationsNode.sortedFieldNames()) {
            val node = operationsNode.get(name)
            val file = fileOf("operations.$name")
            val path = "operations.$name"
            val contextName = optionalText(node, "context")
            if (contextName == null) {
                throw ModelException(
                    ErrorCode.MODEL_SHAPE, file, "$path.context",
                    "期望 三类操作都声明 context；实际 缺少",
                )
            }
            if (contextName !in contexts) {
                throw unresolved(file, "$path.context", "contexts", contextName, contexts.keys)
            }
            val kind = OperationKind.fromWire(node.get("kind").asText())
            val paging = node.get("paging")?.asBoolean() ?: false
            if (paging && kind != OperationKind.QUERY) {
                throw ModelException(
                    ErrorCode.MODEL_SHAPE, file, "$path.paging",
                    "期望 paging 仅用于 query；实际 kind=${kind.wire}",
                )
            }
            operations[name] = OperationSpec(
                name = name,
                kind = kind,
                context = contextName,
                description = optionalText(node, "description"),
                paging = paging,
                input = buildValueFields(node.get("input"), "$path.input", file, typeKinds, aggregateNames),
                output = buildValueFields(node.get("output"), "$path.output", file, typeKinds, aggregateNames),
            )
        }

        val events = linkedMapOf<String, EventSpec>()
        val eventsNode = assembled.get("events") ?: JsonNodeFactory.instance.objectNode()
        for (name in eventsNode.sortedFieldNames()) {
            val node = eventsNode.get(name)
            val file = fileOf("events.$name")
            val path = "events.$name"
            val aggregate = optionalText(node, "aggregate")
            if (aggregate == null) {
                throw ModelException(
                    ErrorCode.MODEL_SHAPE, file, "$path.aggregate",
                    "期望 事件声明 aggregate；实际 缺少",
                )
            }
            if (aggregate !in aggregateNames) {
                throw unresolved(file, "$path.aggregate", "aggregates", aggregate, aggregateNames)
            }
            val kind = EventKind.fromWire(node.get("kind").asText())
            val eventName = optionalText(node, "eventName")
            when (kind) {
                EventKind.INTEGRATION -> if (eventName == null) {
                    throw ModelException(
                        ErrorCode.MODEL_SHAPE, file, "$path.eventName",
                        "期望 kind=integration 时声明 eventName；实际 缺少",
                    )
                }

                EventKind.DOMAIN -> if (eventName != null) {
                    throw ModelException(
                        ErrorCode.MODEL_SHAPE, file, "$path.eventName",
                        "期望 kind=domain 时不含 eventName；实际 $eventName",
                    )
                }
            }
            events[name] = EventSpec(
                name = name,
                kind = kind,
                aggregate = aggregate,
                eventName = eventName,
                description = optionalText(node, "description"),
                fields = buildValueFields(node.get("fields"), "$path.fields", file, typeKinds),
            )
        }

        val endpoints = linkedMapOf<String, EndpointSpec>()
        val endpointsNode = assembled.get("endpoints") ?: JsonNodeFactory.instance.objectNode()
        for (name in endpointsNode.sortedFieldNames()) {
            val node = endpointsNode.get(name)
            val file = fileOf("endpoints.$name")
            val path = "endpoints.$name"
            val transport = Transport.fromWire(node.get("transport").asText())
            val method = optionalText(node, "method")
            val route = optionalText(node, "path")
            when (transport) {
                Transport.HTTP, Transport.RPC -> {
                    if (method == null) {
                        throw ModelException(
                            ErrorCode.MODEL_SHAPE, file, "$path.method",
                            "期望 transport=${transport.wire} 时声明 method；实际 缺少",
                        )
                    }
                    if (route == null) {
                        throw ModelException(
                            ErrorCode.MODEL_SHAPE, file, "$path.path",
                            "期望 transport=${transport.wire} 时声明 path；实际 缺少",
                        )
                    }
                }

                Transport.EVENT -> {
                    if (optionalText(node, "event") == null) {
                        throw ModelException(
                            ErrorCode.MODEL_SHAPE, file, "$path.event",
                            "期望 transport=event 时声明 event；实际 缺少",
                        )
                    }
                    if (method != null) {
                        throw ModelException(
                            ErrorCode.MODEL_SHAPE, file, "$path.method",
                            "期望 transport=event 时不含 method；实际 $method",
                        )
                    }
                    if (route != null) {
                        throw ModelException(
                            ErrorCode.MODEL_SHAPE, file, "$path.path",
                            "期望 transport=event 时不含 path；实际 $route",
                        )
                    }
                }
            }
            val endpointContext = optionalText(node, "context")
            if (endpointContext != null && endpointContext !in contexts) {
                throw unresolved(file, "$path.context", "contexts", endpointContext, contexts.keys)
            }
            if (endpointContext == null) {
                throw ModelException(
                    ErrorCode.MODEL_SHAPE, file, "$path.context",
                    "期望 入口声明 context；实际 缺少",
                )
            }
            endpoints[name] = EndpointSpec(
                name = name,
                transport = transport,
                context = endpointContext,
                method = method,
                path = route,
                event = optionalText(node, "event"),
                operationId = optionalText(node, "operationId"),
                description = optionalText(node, "description"),
                input = buildValueFields(node.get("input"), "$path.input", file, typeKinds),
                output = buildValueFields(node.get("output"), "$path.output", file, typeKinds),
            )
        }

        val types = linkedMapOf<String, TypeSpec>()
        for (name in typeNames) {
            val node = typesNode.get(name)
            val file = fileOf("types.$name")
            val path = "types.$name"
            val kind = typeKinds.getValue(name)
            val storage = optionalText(node, "storage")?.let { EnumStorage.fromWire(it) } ?: EnumStorage.STRING
            val valuesNode = node.get("values")
            val fieldsNode = node.get("fields")
            when (kind) {
                TypeKind.ENUM -> {
                    if (valuesNode == null || valuesNode.isEmpty) {
                        throw ModelException(
                            ErrorCode.MODEL_SHAPE, file, "$path.values",
                            "期望 enum 声明至少一个 values 元素；实际 缺少",
                        )
                    }
                    if (fieldsNode != null) {
                        throw ModelException(
                            ErrorCode.MODEL_SHAPE, file, "$path.fields",
                            "期望 enum 不含 fields；实际 已声明",
                        )
                    }
                }

                TypeKind.VALUE_OBJECT, TypeKind.READ_MODEL -> {
                    if (fieldsNode == null || fieldsNode.isEmpty) {
                        throw ModelException(
                            ErrorCode.MODEL_SHAPE, file, "$path.fields",
                            "期望 ${kind.wire} 声明 fields；实际 缺少",
                        )
                    }
                    if (valuesNode != null) {
                        throw ModelException(
                            ErrorCode.MODEL_SHAPE, file, "$path.values",
                            "期望 ${kind.wire} 不含 values；实际 已声明",
                        )
                    }
                }
            }
            val values = valuesNode?.mapIndexed { index, item ->
                EnumValueSpec(
                    name = item.get("name").asText(),
                    value = item.get("value").asInt(),
                    description = optionalText(item, "description"),
                )
            }?.also { list ->
                val duplicates = list.groupingBy { it.name }.eachCount().filterValues { it > 1 }.keys
                if (duplicates.isNotEmpty()) {
                    throw ModelException(
                        ErrorCode.MODEL_SHAPE, file, "$path.values",
                        "期望 枚举名唯一；实际 重复 ${duplicates.sorted().joinToString(", ")}",
                    )
                }
            } ?: emptyList()
            types[name] = TypeSpec(
                name = name,
                kind = kind,
                storage = storage,
                values = values,
                description = optionalText(node, "description"),
                fields = buildValueFields(fieldsNode, "$path.fields", file, typeKinds),
            )
        }

        return KeelModel(
            project = project,
            contexts = contexts,
            aggregates = aggregates,
            operations = operations,
            events = events,
            endpoints = endpoints,
            types = types,
            sources = files,
        )
    }

    private fun buildField(
        name: String,
        node: JsonNode,
        path: String,
        file: String,
        typeKinds: Map<String, TypeKind>,
    ): FieldSpec {
        val type = parseType(node.get("type").asText(), "$path.type", file)
        resolveColumnType(type, "$path.type", file, typeKinds)
        if (type == FieldType.Named("decimal") && (node.get("precision") == null || node.get("scale") == null)) {
            throw ModelException(
                ErrorCode.MODEL_SHAPE, file, path,
                "期望 decimal 声明 precision 与 scale；实际 缺少 ${missingDecimalParts(node)}",
            )
        }
        val onDeleteText = optionalText(node, "onDelete")
        val onDelete = onDeleteText?.let { OnDelete.fromWire(it) } ?: OnDelete.RESTRICT
        val references = optionalText(node, "references")
        if (onDeleteText != null && references == null) {
            throw ModelException(
                ErrorCode.MODEL_SHAPE, file, "$path.onDelete",
                "期望 onDelete 仅用于声明了 references 的字段；实际 缺少 references",
            )
        }
        return FieldSpec(
            name = name,
            type = type,
            required = node.get("required")?.asBoolean() ?: false,
            max = node.get("max")?.asInt(),
            precision = node.get("precision")?.asInt(),
            scale = node.get("scale")?.asInt(),
            column = optionalText(node, "column"),
            description = optionalText(node, "description"),
            managed = optionalText(node, "managed"),
            references = references,
            onDelete = onDelete,
            defaultValue = optionalText(node, "default"),
        )
    }

    private fun buildValueField(
        name: String,
        node: JsonNode,
        path: String,
        file: String,
        typeKinds: Map<String, TypeKind>,
        operationAggregates: Collection<String>? = null,
    ): ValueFieldSpec {
        val type = parseType(node.get("type").asText(), "$path.type", file)
        if (type is FieldType.AggregateId && operationAggregates != null) {
            if (type.aggregate !in operationAggregates) {
                throw unresolved(file, "$path.type", "aggregates", type.aggregate, operationAggregates)
            }
        } else {
            resolveValueType(type, "$path.type", file, typeKinds)
        }
        if (type == FieldType.Named("decimal") && (node.get("precision") == null || node.get("scale") == null)) {
            throw ModelException(
                ErrorCode.MODEL_SHAPE, file, path,
                "期望 decimal 声明 precision 与 scale；实际 缺少 ${missingDecimalParts(node)}",
            )
        }
        return ValueFieldSpec(
            name = name,
            type = type,
            required = node.get("required")?.asBoolean() ?: false,
            description = optionalText(node, "description"),
            max = node.get("max")?.asInt(),
            precision = node.get("precision")?.asInt(),
            scale = node.get("scale")?.asInt(),
            sourceFile = if (type is FieldType.AggregateId) file else null,
        )
    }

    private fun buildValueFields(
        node: JsonNode?,
        path: String,
        file: String,
        typeKinds: Map<String, TypeKind>,
        operationAggregates: Collection<String>? = null,
    ): Map<String, ValueFieldSpec> {
        if (node == null) return emptyMap()
        val fields = linkedMapOf<String, ValueFieldSpec>()
        for (name in node.fieldNames().asSequence().toList()) {
            fields[name] = buildValueField(name, node.get(name), "$path.$name", file, typeKinds, operationAggregates)
        }
        return fields
    }

    private fun missingDecimalParts(node: JsonNode): String {
        val missing = buildList {
            if (node.get("precision") == null) add("precision")
            if (node.get("scale") == null) add("scale")
        }
        return missing.joinToString(" 与 ")
    }

    private fun parseType(raw: String, path: String, file: String): FieldType =
        try {
            FieldTypeParser.parse(raw)
        } catch (e: IllegalArgumentException) {
            throw ModelException(
                ErrorCode.MODEL_SHAPE, file, path,
                "期望 合法字段类型；实际 ${e.message}", e,
            )
        }

    private fun resolveColumnType(
        type: FieldType,
        path: String,
        file: String,
        typeKinds: Map<String, TypeKind>,
    ) {
        when (type) {
            is FieldType.ListOf, is FieldType.MapOf, is FieldType.AggregateId -> throw ModelException(
                ErrorCode.MODEL_SHAPE, file, path,
                "期望 物理列类型为标量或 types 中的 enum / value-object；实际 ${type.text}",
            )

            is FieldType.Named -> {
                val name = type.name
                if (name in FieldTypeParser.SCALARS) return
                val kind = typeKinds[name] ?: throw unresolved(file, path, "types", name, typeKinds.keys)
                if (kind == TypeKind.READ_MODEL) {
                    throw ModelException(
                        ErrorCode.MODEL_SHAPE, file, path,
                        "期望 物理列引用 enum 或 value-object；实际 $name 是 read-model",
                    )
                }
            }
        }
    }

    private fun resolveValueType(
        type: FieldType,
        path: String,
        file: String,
        typeKinds: Map<String, TypeKind>,
    ) {
        when (type) {
            is FieldType.AggregateId -> throw ModelException(
                ErrorCode.MODEL_SHAPE, file, path,
                "${type.text} 仅用于 Application 操作的直接输入或输出字段",
            )
            is FieldType.ListOf -> resolveValueType(type.element, path, file, typeKinds)
            is FieldType.MapOf -> {
                resolveValueType(type.key, path, file, typeKinds)
                resolveValueType(type.value, path, file, typeKinds)
            }

            is FieldType.Named -> {
                val name = type.name
                if (name in FieldTypeParser.SCALARS) return
                if (name !in typeKinds) throw unresolved(file, path, "types", name, typeKinds.keys)
            }
        }
    }

    private fun buildColumnEntry(
        node: JsonNode,
        path: String,
        file: String,
        fieldNames: Collection<String>,
    ): ColumnEntry {
        val columns = node.get("columns").map { it.asText() }
        columns.forEachIndexed { index, column ->
            if (column !in fieldNames) {
                throw ModelException(
                    ErrorCode.MODEL_SHAPE, file, "$path[$index].columns",
                    "期望 引用已定义字段；实际 $column 不存在",
                )
            }
        }
        return ColumnEntry(columns, optionalText(node, "name"))
    }

    private fun unresolved(
        file: String,
        path: String,
        scope: String,
        name: String,
        defined: Collection<String>,
    ): ModelException {
        val listed = if (defined.isEmpty()) "（无）" else defined.sorted().take(10).joinToString(", ")
        return ModelException(
            ErrorCode.UNRESOLVED_REFERENCE, file, path,
            "引用未解析；期望 $scope 中存在 $name；实际 已定义 $listed",
        )
    }

    private fun optionalText(node: JsonNode, field: String): String? {
        val value = node.get(field) ?: return null
        if (value.isNull) return null
        return value.asText().ifEmpty { null }
    }

    private fun JsonNode?.sortedFieldNames(): List<String> =
        this?.fieldNames()?.asSequence()?.toList()?.sorted() ?: emptyList()

    private data class Site(val file: String, val node: JsonNode)

    private data class ColumnEntry(val columns: List<String>, val name: String?)
}
