package com.only4.keel.plugin.pipeline.config

import com.fasterxml.jackson.core.JsonParser
import com.fasterxml.jackson.core.JsonToken
import com.fasterxml.jackson.databind.JsonNode
import com.fasterxml.jackson.databind.ObjectMapper
import com.fasterxml.jackson.dataformat.yaml.YAMLFactory
import com.only4.keel.plugin.pipeline.api.ArtifactLayoutConfig
import com.only4.keel.plugin.pipeline.api.ArtifactLayoutResolver
import com.only4.keel.plugin.pipeline.api.ArtifactLayoutRule
import com.only4.keel.plugin.pipeline.api.AnalysisConfig
import com.only4.keel.plugin.pipeline.api.DatabaseConfig
import com.only4.keel.plugin.pipeline.api.ConflictPolicy
import com.only4.keel.plugin.pipeline.api.GeneratorConfig
import com.only4.keel.plugin.pipeline.api.ManagedFieldDefaultsConfig
import com.only4.keel.plugin.pipeline.api.PackageLayout
import com.only4.keel.plugin.pipeline.api.PipelineContributionConfig
import com.only4.keel.plugin.pipeline.api.PipelineExtensionConfig
import com.only4.keel.plugin.pipeline.api.ProjectConfig
import com.only4.keel.plugin.pipeline.api.ProjectLayout
import com.only4.keel.plugin.pipeline.api.RegenerationConfig
import com.only4.keel.plugin.pipeline.api.TemplateConfig
import com.only4.keel.plugin.pipeline.api.TypeRegistryConfig
import com.only4.keel.plugin.pipeline.api.TypeRegistryConverter
import com.only4.keel.plugin.pipeline.api.TypeRegistryEntry
import java.io.IOException
import java.nio.file.Files
import java.nio.file.InvalidPathException
import java.nio.file.Path
import java.util.ArrayDeque
import java.util.Locale
import java.util.regex.Pattern
import org.yaml.snakeyaml.DumperOptions
import org.yaml.snakeyaml.LoaderOptions
import org.yaml.snakeyaml.Yaml
import org.yaml.snakeyaml.constructor.SafeConstructor
import org.yaml.snakeyaml.nodes.Tag
import org.yaml.snakeyaml.representer.Representer
import org.yaml.snakeyaml.resolver.Resolver

/**
 * `<projectDir>/keel.yaml` 的严格解析器。
 *
 * 只解释 `model:` 之外的段；`model:` 子树原样交给 `keel-model-loader`。文件只读取一次，
 * 解析出的 YAML 树同时暴露给调用方复用。
 */
object KeelConfigLoader {
    const val FILE_NAME = "keel.yaml"

    private val yamlMapper: ObjectMapper = ObjectMapper(YAMLFactory()).apply {
        enable(JsonParser.Feature.STRICT_DUPLICATE_DETECTION)
    }
    private val duplicateDetectionMapper: ObjectMapper = ObjectMapper(YAMLFactory())
    private val plainMapper: ObjectMapper = ObjectMapper()

    private val topLevelKeys = setOf(
        "project",
        "modules",
        "types",
        "analysis",
        "database",
        "regeneration",
        "generators",
        "templates",
        "artifactLayout",
        "managedFields",
        "pipelineExtensions",
        "model",
    )
    private val projectKeys = setOf("basePackage", "layout")
    private val typeKeys = setOf("registry", "registryFile", "enumManifests", "valueObjectManifests")
    private val typeEntryKeys = setOf("fqn", "converter")
    private val converterKeys = setOf("kind", "fqn")
    private val sourceKeys = setOf("options")
    private val generatorKeys = setOf("options")
    private val templateKeys = setOf("preset", "overrideDirs", "conflictPolicy", "templateConflictPolicies")
    private val managedFieldKeys = setOf("identifierDefaultPolicy", "columnPolicyDefaults")
    private val packageLayoutKeys = setOf("packageRoot", "packageSuffix", "defaultPackage")
    private val artifactRuleKeys = setOf("id")

    private val packageLayoutNames = listOf(
        "aggregate",
        "aggregateSchema",
        "aggregateRepository",
        "aggregateSharedEnum",
        "designEndpoint",
        "designEndpointHandler",
        "designCommand",
        "designQuery",
        "designCapability",
        "designQueryHandler",
        "designCapabilityHandler",
        "designDomainEvent",
        "designDomainEventHandler",
        "designIntegrationEvent",
        "designIntegrationEventSubscriber",
        "designDomainServicePackage",
    )
    private val artifactRuleNames = listOf("designDomainService", "valueObject", "valueObjectJsonConverter")
    private val artifactLayoutKeys = (packageLayoutNames + artifactRuleNames).toSet()

    private val reservedTypeNames = setOf(
        "Any", "Array", "Boolean", "Byte", "Char", "Collection", "Double", "Float", "Int",
        "Iterable", "List", "Long", "Map", "MutableCollection", "MutableIterable", "MutableList",
        "MutableMap", "MutableSet", "Nothing", "Number", "Pair", "Sequence", "Set", "Short",
        "String", "Triple", "Unit",
    )
    private val duplicateFieldPattern = Regex("""Duplicate field '([^']+)'""")

    fun load(projectDir: Path): KeelProjectConfig {
        val rootDir = projectDir.toAbsolutePath().normalize()
        val file = rootDir.resolve(FILE_NAME)
        if (!Files.isRegularFile(file)) {
            throw KeelConfigException("", "期望 存在 $FILE_NAME；实际 未找到 $file")
        }
        val content = try {
            Files.readString(file, Charsets.UTF_8)
        } catch (failure: IOException) {
            throw KeelConfigException("", "期望 可读取 $FILE_NAME；实际 ${failure.message}", failure)
        }
        return parse(rootDir, content)
    }

    fun parse(projectDir: Path, content: String): KeelProjectConfig {
        val rootDir = projectDir.toAbsolutePath().normalize()
        val tree = readTree(content)
        return KeelProjectConfig(rootDir, buildConfig(tree, rootDir), tree)
    }

    private fun readTree(content: String): JsonNode {
        val parser = try {
            yamlMapper.factory.createParser(content)
        } catch (failure: IOException) {
            throw KeelConfigException("", "期望 YAML 语法合法；实际 ${failure.message}", failure)
        }
        parser.use { stream ->
            val first = try {
                yamlMapper.readTree<JsonNode>(stream)
            } catch (failure: IOException) {
                duplicateKeyPath(content)?.let { path ->
                    throw KeelConfigException(
                        path,
                        "期望 同一映射内键唯一；实际 重复键 ${path.substringAfterLast('.')}",
                        failure,
                    )
                }
                val duplicatedField = duplicateFieldPattern
                    .find(failure.message.orEmpty())
                    ?.groupValues
                    ?.get(1)
                if (duplicatedField != null) {
                    throw KeelConfigException(
                        duplicatedField,
                        "期望 同一映射内键唯一；实际 重复键 $duplicatedField",
                        failure,
                    )
                }
                throw KeelConfigException(
                    "",
                    "期望 YAML 语法合法且同一映射内键唯一；实际 ${failure.message}",
                    failure,
                )
            }
            try {
                if (stream.nextToken() != null) {
                    throw KeelConfigException("", "期望 单个 YAML 文档；实际 存在第二个文档")
                }
            } catch (failure: IOException) {
                throw KeelConfigException("", "期望 单个 YAML 文档；实际 ${failure.message}", failure)
            }
            if (first == null || first.isNull) {
                throw KeelConfigException("", "期望 $FILE_NAME 顶层是映射；实际 空文档")
            }
            val tree = parseYaml12Core(content)
            if (!first.isObject || !tree.isObject) {
                throw KeelConfigException("", "期望 $FILE_NAME 顶层是映射；实际 ${first.typeName()}")
            }
            return tree
        }
    }

    /**
     * Jackson 使用的 SnakeYAML resolver 是 YAML 1.1 隐式类型（`yes`/`on` 会变成布尔）。
     * `keel.yaml` 声明 YAML 1.2 core schema，这里用同一份文本按 1.2 core 重新解析取值。
     * 结构与重复键仍由上面的 Jackson 严格解析负责。
     */
    private fun parseYaml12Core(content: String): JsonNode {
        val loaderOptions = LoaderOptions().apply {
            isAllowDuplicateKeys = false
        }
        val yaml = Yaml(
            SafeConstructor(loaderOptions),
            Representer(DumperOptions()),
            DumperOptions(),
            loaderOptions,
            Yaml12CoreResolver(),
        )
        val value = try {
            yaml.load<Any?>(content)
        } catch (failure: RuntimeException) {
            throw KeelConfigException("", "期望 YAML 语法合法；实际 ${failure.message}", failure)
        }
        return plainMapper.valueToTree(value)
    }

    /**
     * Jackson 的严格重复键错误只带字段名，不给出完整 YAML 路径。这里在同一份已读入内容上
     * 做一次 token 级校验，仅用于把错误定位到 `[keel.yaml] <键路径>`。
     */
    private fun duplicateKeyPath(content: String): String? {
        val parser = try {
            duplicateDetectionMapper.factory.createParser(content)
        } catch (_: IOException) {
            return null
        }
        return parser.use { stream ->
            data class MappingFrame(val path: String, val keys: MutableSet<String>)
            data class SequenceFrame(val path: String, var index: Int = 0)

            val frames = ArrayDeque<Any>()
            var pendingPath: String? = null

            fun nextSequenceElementPath(): String? {
                val sequence = frames.peekLast() as? SequenceFrame ?: return null
                return "${sequence.path}[${sequence.index++}]"
            }

            while (true) {
                val token = try {
                    stream.nextToken()
                } catch (_: IOException) {
                    return@use null
                } ?: break
                when (token) {
                    JsonToken.START_OBJECT -> {
                        val path = pendingPath ?: nextSequenceElementPath().orEmpty()
                        frames.addLast(MappingFrame(path, linkedSetOf()))
                        pendingPath = null
                    }

                    JsonToken.START_ARRAY -> {
                        val path = pendingPath ?: nextSequenceElementPath().orEmpty()
                        frames.addLast(SequenceFrame(path))
                        pendingPath = null
                    }

                    JsonToken.FIELD_NAME -> {
                        val parent = frames.peekLast() as? MappingFrame ?: return@use null
                        val name = stream.currentName()
                        val path = if (parent.path.isEmpty()) name else "${parent.path}.$name"
                        if (!parent.keys.add(name)) {
                            return@use path
                        }
                        pendingPath = path
                    }

                    JsonToken.END_OBJECT, JsonToken.END_ARRAY -> {
                        if (frames.isNotEmpty()) {
                            frames.removeLast()
                        }
                        pendingPath = null
                    }

                    else -> {
                        (frames.peekLast() as? SequenceFrame)?.let { sequence ->
                            sequence.index++
                        }
                        pendingPath = null
                    }
                }
            }
            null
        }
    }

    private fun buildConfig(root: JsonNode, projectDir: Path): ProjectConfig {
        // `sources` 是已删除的声明面；先给出定向错误，而不是笼统的“未知键”。
        if (root.fieldOrNull("sources") != null) {
            throw KeelConfigException(
                "sources",
                "期望 不再声明生成输入源；实际 模型是唯一声明输入，请删除 sources 段",
            )
        }
        root.rejectUnknownKeys("", topLevelKeys)

        val projectNode = root.fieldOrNull("project")?.requireObject("project")
            ?: throw KeelConfigException("project", "期望 存在 project 段；实际 缺少")
        projectNode.rejectUnknownKeys("project", projectKeys)
        val basePackage = projectNode.fieldOrNull("basePackage")
            ?.requireText("project.basePackage")
            ?.takeIf { it.isNotBlank() }
            ?: throw KeelConfigException("project.basePackage", "期望 非空字符串；实际 缺少")
        validatePackageFragment(basePackage, "project.basePackage", allowBlank = false)

        val layout = projectNode.fieldOrNull("layout")?.let { node ->
            when (node.requireText("project.layout").lowercase(Locale.ROOT)) {
                "single-module" -> ProjectLayout.SINGLE_MODULE
                "multi-module" -> ProjectLayout.MULTI_MODULE
                else -> throw KeelConfigException(
                    "project.layout",
                    "期望 single-module | multi-module；实际 ${node.asText()}",
                )
            }
        } ?: ProjectLayout.MULTI_MODULE

        val modules = parseModules(root.fieldOrNull("modules"))
        when (layout) {
            ProjectLayout.SINGLE_MODULE -> if (modules.isNotEmpty()) {
                throw KeelConfigException(
                    "modules",
                    "期望 layout: single-module 时不声明 modules；实际 声明了 ${modules.keys.sorted().joinToString(", ")}",
                )
            }

            ProjectLayout.MULTI_MODULE -> if (modules.isEmpty()) {
                throw KeelConfigException("modules", "期望 layout: multi-module 时至少声明一个模块角色；实际 缺少")
            }
        }

        val typeRegistry = parseTypes(root.fieldOrNull("types"), projectDir)
        val analysis = parseAnalysis(root.fieldOrNull("analysis"), projectDir)
        val database = parseDatabase(root.fieldOrNull("database"))
        val regeneration = parseRegeneration(root.fieldOrNull("regeneration"), projectDir)
        val generators = parseProviderMap(root.fieldOrNull("generators"), "generators") { GeneratorConfig(options = it) }
        val templates = parseTemplates(root.fieldOrNull("templates"), projectDir)
        val artifactLayout = parseArtifactLayout(root.fieldOrNull("artifactLayout"))
        val managedFields = parseManagedFields(root.fieldOrNull("managedFields"))
        val pipelineExtensions = parsePipelineExtensions(root.fieldOrNull("pipelineExtensions"))

        try {
            ArtifactLayoutResolver(basePackage, artifactLayout)
        } catch (failure: IllegalArgumentException) {
            throw KeelConfigException(
                "artifactLayout",
                "${failure.message}",
                failure,
            )
        }

        return ProjectConfig(
            basePackage = basePackage,
            layout = layout,
            modules = modules,
            typeRegistry = typeRegistry,
            analysis = analysis,
            database = database,
            regeneration = regeneration,
            generators = generators,
            templates = templates,
            artifactLayout = artifactLayout,
            managedFields = managedFields,
            pipelineExtensions = pipelineExtensions,
        )
    }

    private fun parsePipelineExtensions(node: JsonNode?): Map<String, PipelineExtensionConfig> {
        if (node == null) {
            return emptyMap()
        }
        node.requireObject("pipelineExtensions")
        val extensions = linkedMapOf<String, PipelineExtensionConfig>()
        node.fields().forEach { (rawExtensionId, value) ->
            val extensionId = rawExtensionId.trim()
            val extensionPath = "pipelineExtensions.$rawExtensionId"
            if (extensionId.isEmpty()) {
                throw KeelConfigException(extensionPath, "期望 非空 id；实际 空白")
            }
            if (extensions.containsKey(extensionId)) {
                throw KeelConfigException(extensionPath, "期望 extension id 唯一；实际 重复 $extensionId")
            }

            value.requireObject(extensionPath).rejectUnknownKeys(extensionPath, setOf("contributions"))
            val contributionsNode = value.fieldOrNull("contributions")
            val contributions = linkedMapOf<String, PipelineContributionConfig>()
            if (contributionsNode != null) {
                val contributionsPath = "$extensionPath.contributions"
                contributionsNode.requireObject(contributionsPath)
                contributionsNode.fields().forEach { (rawContributionId, contributionValue) ->
                    val contributionId = rawContributionId.trim()
                    val contributionPath = "$contributionsPath.$rawContributionId"
                    if (contributionId.isEmpty()) {
                        throw KeelConfigException(contributionPath, "期望 非空 id；实际 空白")
                    }
                    if (contributions.containsKey(contributionId)) {
                        throw KeelConfigException(
                            contributionPath,
                            "期望 contribution id 唯一；实际 重复 $contributionId",
                        )
                    }
                    contributionValue.requireObject(contributionPath)
                        .rejectUnknownKeys(contributionPath, setOf("options"))
                    val optionsNode = contributionValue.fieldOrNull("options")
                    val options = linkedMapOf<String, String>()
                    if (optionsNode != null) {
                        val optionsPath = "$contributionPath.options"
                        optionsNode.requireObject(optionsPath)
                        optionsNode.fields().forEach { (rawOption, optionValue) ->
                            val option = rawOption.trim()
                            val optionPath = "$optionsPath.$rawOption"
                            if (option.isEmpty()) {
                                throw KeelConfigException(optionPath, "期望 非空 option 名称；实际 空白")
                            }
                            if (options.containsKey(option)) {
                                throw KeelConfigException(optionPath, "期望 option 名称唯一；实际 重复 $option")
                            }
                            options[option] = optionValue.requireText(optionPath)
                        }
                    }
                    contributions[contributionId] = PipelineContributionConfig(
                        id = contributionId,
                        options = options,
                    )
                }
            }
            extensions[extensionId] = PipelineExtensionConfig(
                id = extensionId,
                contributions = contributions,
            )
        }
        return extensions
    }

    /**
     * `analysis.inputDirs`：分析通道的 IR 目录。路径按项目根解析成绝对路径，
     * 让 CLI 与 Gradle 不依赖进程工作目录。
     */
    private fun parseAnalysis(node: JsonNode?, projectDir: Path): AnalysisConfig {
        val root = projectDir.toAbsolutePath().normalize()
        if (node == null) {
            return AnalysisConfig(projectDir = root.toString())
        }
        node.requireObject("analysis")
        node.rejectUnknownKeys("analysis", setOf("inputDirs"))
        val dirsNode = node.fieldOrNull("inputDirs")
        if (dirsNode == null || dirsNode.isNull) {
            return AnalysisConfig(projectDir = root.toString())
        }
        if (!dirsNode.isArray) {
            throw KeelConfigException("analysis.inputDirs", "期望 字符串数组；实际 ${dirsNode.nodeType}")
        }
        val dirs = dirsNode.mapIndexed { index, item ->
            if (!item.isTextual || item.asText().isBlank()) {
                throw KeelConfigException(
                    "analysis.inputDirs[$index]",
                    "期望 非空字符串；实际 $item",
                )
            }
            val raw = item.asText()
            val path = Path.of(raw)
            (if (path.isAbsolute) path else root.resolve(raw)).toAbsolutePath().normalize().toString()
        }
        return AnalysisConfig(inputDirs = dirs, projectDir = root.toString())
    }

    /** `database.dialect`：物理库方言，取 h2 | mysql | mariadb | postgresql。 */
    private fun parseDatabase(node: JsonNode?): DatabaseConfig {
        if (node == null) {
            return DatabaseConfig()
        }
        node.requireObject("database")
        node.rejectUnknownKeys("database", setOf("dialect"))
        val dialectNode = node.fieldOrNull("dialect") ?: return DatabaseConfig()
        if (!dialectNode.isTextual || dialectNode.asText().isBlank()) {
            throw KeelConfigException("database.dialect", "期望 非空字符串；实际 $dialectNode")
        }
        val dialect = dialectNode.asText().trim().lowercase(Locale.ROOT)
        if (dialect !in setOf("h2", "mysql", "mariadb", "postgresql")) {
            throw KeelConfigException(
                "database.dialect",
                "期望 h2 | mysql | mariadb | postgresql；实际 $dialect",
            )
        }
        return DatabaseConfig(dialect = dialect)
    }

    /** `regeneration.lockFile` / `regeneration.generatorHome`：再生成状态与历史生成器位置。 */
    private fun parseRegeneration(node: JsonNode?, projectDir: Path): RegenerationConfig {
        if (node == null) {
            return RegenerationConfig()
        }
        node.requireObject("regeneration")
        node.rejectUnknownKeys("regeneration", setOf("lockFile", "generatorHome"))
        val lockFile = node.fieldOrNull("lockFile")
            ?.requireText("regeneration.lockFile")
            ?.takeIf { it.isNotBlank() }
            ?.let { path -> normalizeRelativePath(path, "regeneration.lockFile") }
            ?: "keel.lock"
        val generatorHome = node.fieldOrNull("generatorHome")
            ?.requireText("regeneration.generatorHome")
            ?.takeIf { it.isNotBlank() }
            ?.let { raw ->
                val path = Path.of(raw)
                (if (path.isAbsolute) path else projectDir.resolve(raw)).toAbsolutePath().normalize().toString()
            }
        return RegenerationConfig(lockFile = lockFile, generatorHome = generatorHome)
    }

    private fun parseModules(node: JsonNode?): Map<String, String> {
        if (node == null) {
            return emptyMap()
        }
        node.requireObject("modules")
        val modules = linkedMapOf<String, String>()
        node.fields().forEach { (role, value) ->
            val path = "modules.$role"
            val roleName = role.trim()
            if (roleName.isEmpty()) {
                throw KeelConfigException(path, "期望 非空模块角色；实际 空白")
            }
            val relativePath = normalizeRelativePath(value.requireText(path), path)
            modules[roleName] = relativePath
        }
        return modules
    }

    private fun parseTypes(node: JsonNode?, projectDir: Path): TypeRegistryConfig {
        if (node == null) {
            return TypeRegistryConfig()
        }
        node.requireObject("types")
        node.rejectUnknownKeys("types", typeKeys)

        val inlineEntries = linkedMapOf<String, TypeRegistryEntry>()
        node.fieldOrNull("registry")?.let { registryNode ->
            registryNode.requireObject("types.registry")
            registryNode.fields().forEach { (rawName, entryNode) ->
                val name = rawName.trim()
                val path = "types.registry.$rawName"
                if (name.isEmpty()) {
                    throw KeelConfigException(path, "期望 非空类型名；实际 空白")
                }
                if (name.contains('.')) {
                    throw KeelConfigException(path, "期望 简单类型名；实际 $name")
                }
                if (name in reservedTypeNames) {
                    throw KeelConfigException(path, "期望 不覆盖内建类型；实际 $name")
                }
                if (name in inlineEntries) {
                    throw KeelConfigException(path, "期望 类型名唯一；实际 重复 $name")
                }
                inlineEntries[name] = parseTypeRegistryEntry(entryNode.requireObject(path), path)
            }
        }

        val registryFileRaw = node.fieldOrNull("registryFile")
            ?.requireText("types.registryFile")
            ?.takeIf { it.isNotBlank() }
            .orEmpty()
        val registryFile = if (registryFileRaw.isEmpty()) {
            ""
        } else {
            normalizeRelativePath(registryFileRaw, "types.registryFile")
        }
        val fileEntries = if (registryFile.isEmpty()) {
            emptyMap()
        } else {
            loadTypeRegistryFile(projectDir.resolve(registryFile), "types.registryFile")
        }

        val duplicated = fileEntries.keys.intersect(inlineEntries.keys).sorted()
        if (duplicated.isNotEmpty()) {
            throw KeelConfigException(
                "types.registry.${duplicated.first()}",
                "期望 类型名在 registryFile 与内联 registry 间唯一；实际 重复 ${duplicated.joinToString(", ")}",
            )
        }

        return TypeRegistryConfig(
            entries = fileEntries + inlineEntries,
            registryFile = registryFile,
            enumManifestFiles = node.fieldOrNull("enumManifests")
                ?.requireTextList("types.enumManifests")
                ?.map { path -> normalizeRelativePath(path, "types.enumManifests") }
                .orEmpty(),
            valueObjectManifestFiles = node.fieldOrNull("valueObjectManifests")
                ?.requireTextList("types.valueObjectManifests")
                ?.map { path -> normalizeRelativePath(path, "types.valueObjectManifests") }
                .orEmpty(),
        )
    }

    private fun parseTypeRegistryEntry(node: JsonNode, path: String): TypeRegistryEntry {
        node.rejectUnknownKeys(path, typeEntryKeys)
        val fqn = node.fieldOrNull("fqn")?.requireText("$path.fqn") ?: throw KeelConfigException(
            "$path.fqn",
            "期望 完整限定名；实际 缺少",
        )
        validateQualifiedName(fqn, "$path.fqn")
        val converter = node.fieldOrNull("converter")?.let { converterNode ->
            parseConverterObject(converterNode, "$path.converter")
        } ?: TypeRegistryConverter.nested()
        return TypeRegistryEntry(fqn = fqn, converter = converter)
    }

    private fun parseConverterObject(node: JsonNode, path: String): TypeRegistryConverter {
        node.requireObject(path)
        node.rejectUnknownKeys(path, converterKeys)
        val kindText = node.fieldOrNull("kind")
            ?.requireText("$path.kind")
            ?: "nested"
        val converterFqn = node.fieldOrNull("fqn")?.requireText("$path.fqn")
        return when (kindText.lowercase(Locale.ROOT)) {
            "none" -> {
                if (converterFqn != null) {
                    throw KeelConfigException("$path.fqn", "期望 kind: none 时不声明 fqn；实际 $converterFqn")
                }
                TypeRegistryConverter.none()
            }

            "nested" -> {
                if (converterFqn != null) {
                    throw KeelConfigException("$path.fqn", "期望 kind: nested 时不声明 fqn；实际 $converterFqn")
                }
                TypeRegistryConverter.nested()
            }

            "explicit" -> {
                val explicit = converterFqn ?: throw KeelConfigException(
                    "$path.fqn",
                    "期望 kind: explicit 时声明 fqn；实际 缺少",
                )
                validateQualifiedName(explicit, "$path.fqn")
                TypeRegistryConverter.explicit(explicit)
            }

            else -> throw KeelConfigException(
                "$path.kind",
                "期望 none | nested | explicit；实际 $kindText",
            )
        }
    }

    private fun loadTypeRegistryFile(file: Path, path: String): Map<String, TypeRegistryEntry> {
        if (!Files.isRegularFile(file)) {
            throw KeelConfigException(path, "期望 文件存在；实际 未找到 $file")
        }
        val node = try {
            com.only4.keel.plugin.pipeline.json.PipelineJson.newMapper().readTree(file.toFile())
        } catch (failure: IOException) {
            throw KeelConfigException(path, "期望 合法 JSON；实际 ${failure.message}", failure)
        } ?: throw KeelConfigException(path, "期望 JSON 对象；实际 空文档")
        if (!node.isObject) {
            throw KeelConfigException(path, "期望 JSON 对象；实际 ${node.typeName()}")
        }
        val entries = linkedMapOf<String, TypeRegistryEntry>()
        node.fields().forEach { (rawName, entryNode) ->
            val name = rawName.trim()
            val entryPath = "$path.$rawName"
            if (name.isEmpty() || name.contains('.')) {
                throw KeelConfigException(entryPath, "期望 简单类型名；实际 $rawName")
            }
            if (name in reservedTypeNames) {
                throw KeelConfigException(entryPath, "期望 不覆盖内建类型；实际 $name")
            }
            entries[name] = parseTypeRegistryFileEntry(entryNode.requireObject(entryPath), entryPath)
        }
        return entries
    }

    /**
     * `types.registryFile` 是已发布的旧 JSON 注册表格式：`converter` 既可能是
     * `false | "nested" | "<converter Fqn>"`，也可能是新对象形状。keel.yaml 内联 registry
     * 仍只接受对象；这里仅保留注册表文件已有的数据形状。
     */
    private fun parseTypeRegistryFileEntry(node: JsonNode, path: String): TypeRegistryEntry {
        node.rejectUnknownKeys(path, typeEntryKeys)
        val fqn = node.fieldOrNull("fqn")?.requireText("$path.fqn") ?: throw KeelConfigException(
            "$path.fqn",
            "期望 完整限定名；实际 缺少",
        )
        validateQualifiedName(fqn, "$path.fqn")
        val converterNode = node.fieldOrNull("converter")
        val converter = when {
            converterNode == null -> TypeRegistryConverter.nested()
            converterNode.isObject -> parseConverterObject(converterNode, "$path.converter")
            converterNode.isBoolean -> when {
                !converterNode.booleanValue() -> TypeRegistryConverter.none()
                else -> throw KeelConfigException(
                    "$path.converter",
                    "期望 false、\"nested\" 或转换器完整限定名；实际 true",
                )
            }

            converterNode.isTextual -> {
                val value = converterNode.textValue()
                if (value == "nested") {
                    TypeRegistryConverter.nested()
                } else {
                    validateQualifiedName(value, "$path.converter")
                    TypeRegistryConverter.explicit(value)
                }
            }

            else -> throw KeelConfigException(
                "$path.converter",
                "期望 false、\"nested\" 或转换器完整限定名；实际 ${converterNode.typeName()}",
            )
        }
        return TypeRegistryEntry(fqn = fqn, converter = converter)
    }

    private fun <T> parseProviderMap(
        node: JsonNode?,
        path: String,
        factory: (Map<String, Any?>) -> T,
    ): Map<String, T> {
        if (node == null) {
            return emptyMap()
        }
        node.requireObject(path)
        val result = linkedMapOf<String, T>()
        node.fields().forEach { (rawId, value) ->
            val id = rawId.trim()
            val entryPath = "$path.$rawId"
            if (id.isEmpty()) {
                throw KeelConfigException(entryPath, "期望 非空 id；实际 空白")
            }
            value.requireObject(entryPath).rejectUnknownKeys(entryPath, sourceKeys)
            val options = value.fieldOrNull("options")?.let { optionsNode ->
                optionsNode.requireObject("$entryPath.options")
                toKotlinMap(optionsNode)
            }.orEmpty()
            result[id] = factory(options)
        }
        return result
    }

    private fun parseTemplates(node: JsonNode?, projectDir: Path): TemplateConfig {
        val defaults = TemplateConfig(
            preset = "ddd-default",
            overrideDirs = emptyList(),
            conflictPolicy = ConflictPolicy.SKIP,
        )
        if (node == null) {
            return defaults
        }
        node.requireObject("templates")
        node.rejectUnknownKeys("templates", templateKeys)

        val preset = node.fieldOrNull("preset")
            ?.requireText("templates.preset")
            ?.takeIf { it.isNotBlank() }
            ?: defaults.preset
        val overrideDirs = node.fieldOrNull("overrideDirs")
            ?.requireTextList("templates.overrideDirs")
            ?.map { dir -> normalizeRelativePath(dir, "templates.overrideDirs") }
            ?.map { dir -> projectDir.resolve(dir).toAbsolutePath().normalize().toString() }
            .orEmpty()
        val conflictPolicy = node.fieldOrNull("conflictPolicy")
            ?.let { parseConflictPolicy(it, "templates.conflictPolicy") }
            ?: defaults.conflictPolicy
        val templateConflictPolicies = node.fieldOrNull("templateConflictPolicies")?.let { policiesNode ->
            policiesNode.requireObject("templates.templateConflictPolicies")
            val policies = linkedMapOf<String, ConflictPolicy>()
            policiesNode.fields().forEach { (rawTemplateId, value) ->
                val templateId = rawTemplateId.trim()
                val path = "templates.templateConflictPolicies.$rawTemplateId"
                if (templateId.isEmpty()) {
                    throw KeelConfigException(path, "期望 非空模板 id；实际 空白")
                }
                if (policies.containsKey(templateId)) {
                    throw KeelConfigException(path, "期望 模板 id 唯一；实际 重复 $templateId")
                }
                policies[templateId] = parseConflictPolicy(value, path)
            }
            policies
        }.orEmpty()

        return TemplateConfig(
            preset = preset,
            overrideDirs = overrideDirs,
            conflictPolicy = conflictPolicy,
            templateConflictPolicies = templateConflictPolicies,
        )
    }

    private fun parseConflictPolicy(node: JsonNode, path: String): ConflictPolicy {
        val value = node.requireText(path)
        return when (value.lowercase(Locale.ROOT)) {
            "skip" -> ConflictPolicy.SKIP
            "overwrite" -> ConflictPolicy.OVERWRITE
            "fail" -> ConflictPolicy.FAIL
            else -> throw KeelConfigException(path, "期望 skip | overwrite | fail；实际 $value")
        }
    }

    private fun parseArtifactLayout(node: JsonNode?): ArtifactLayoutConfig {
        val defaults = ArtifactLayoutConfig()
        if (node == null) {
            return defaults
        }
        node.requireObject("artifactLayout")
        node.rejectUnknownKeys("artifactLayout", artifactLayoutKeys)

        val packageLayouts = packageLayoutNames.associateWith { name ->
            val default = packageLayoutOf(defaults, name)
            node.fieldOrNull(name)?.let { value ->
                parsePackageLayout(value, "artifactLayout.$name", default)
            } ?: default
        }
        val rules = artifactRuleNames.associateWith { name ->
            val default = artifactRuleOf(defaults, name)
            node.fieldOrNull(name)?.let { value ->
                parseArtifactRule(value, "artifactLayout.$name", default)
            } ?: default
        }

        return ArtifactLayoutConfig(
            aggregate = packageLayouts.getValue("aggregate"),
            aggregateSchema = packageLayouts.getValue("aggregateSchema"),
            aggregateRepository = packageLayouts.getValue("aggregateRepository"),
            aggregateSharedEnum = packageLayouts.getValue("aggregateSharedEnum"),
            designEndpoint = packageLayouts.getValue("designEndpoint"),
            designEndpointHandler = packageLayouts.getValue("designEndpointHandler"),
            designCommand = packageLayouts.getValue("designCommand"),
            designQuery = packageLayouts.getValue("designQuery"),
            designCapability = packageLayouts.getValue("designCapability"),
            designQueryHandler = packageLayouts.getValue("designQueryHandler"),
            designCapabilityHandler = packageLayouts.getValue("designCapabilityHandler"),
            designDomainEvent = packageLayouts.getValue("designDomainEvent"),
            designDomainEventHandler = packageLayouts.getValue("designDomainEventHandler"),
            designIntegrationEvent = packageLayouts.getValue("designIntegrationEvent"),
            designIntegrationEventSubscriber = packageLayouts.getValue("designIntegrationEventSubscriber"),
            designDomainServicePackage = packageLayouts.getValue("designDomainServicePackage"),
            designDomainService = rules.getValue("designDomainService"),
            valueObject = rules.getValue("valueObject"),
            valueObjectJsonConverter = rules.getValue("valueObjectJsonConverter"),
        )
    }

    private fun parsePackageLayout(node: JsonNode, path: String, default: PackageLayout): PackageLayout {
        node.requireObject(path)
        node.rejectUnknownKeys(path, packageLayoutKeys)
        return PackageLayout(
            packageRoot = node.fieldOrNull("packageRoot")?.let { value ->
                val fragment = value.requireText("$path.packageRoot")
                validatePackageFragment(fragment, "$path.packageRoot")
                fragment
            } ?: default.packageRoot,
            packageSuffix = node.fieldOrNull("packageSuffix")?.let { value ->
                val fragment = value.requireText("$path.packageSuffix")
                validatePackageFragment(fragment, "$path.packageSuffix")
                fragment
            } ?: default.packageSuffix,
            defaultPackage = node.fieldOrNull("defaultPackage")?.let { value ->
                val fragment = value.requireText("$path.defaultPackage")
                validatePackageFragment(fragment, "$path.defaultPackage")
                fragment
            } ?: default.defaultPackage,
        )
    }

    private fun parseArtifactRule(node: JsonNode, path: String, default: ArtifactLayoutRule): ArtifactLayoutRule {
        node.requireObject(path)
        node.rejectUnknownKeys(path, artifactRuleKeys)
        return ArtifactLayoutRule(
            id = node.fieldOrNull("id")?.requireText("$path.id")?.takeIf { it.isNotBlank() }
                ?: default.id,
        )
    }

    private fun parseManagedFields(node: JsonNode?): ManagedFieldDefaultsConfig {
        val defaults = ManagedFieldDefaultsConfig()
        if (node == null) {
            return defaults
        }
        node.requireObject("managedFields")
        node.rejectUnknownKeys("managedFields", managedFieldKeys)

        val identifierDefaultPolicy = node.fieldOrNull("identifierDefaultPolicy")
            ?.requireText("managedFields.identifierDefaultPolicy")
            ?.takeIf { it.isNotBlank() }
            ?: defaults.identifierDefaultPolicy
        rejectRetiredApplicationIdentifierPolicy(
            identifierDefaultPolicy,
            "managedFields.identifierDefaultPolicy",
        )

        val columnPolicyDefaults = linkedMapOf<String, String>()
        node.fieldOrNull("columnPolicyDefaults")?.let { policiesNode ->
            policiesNode.requireObject("managedFields.columnPolicyDefaults")
            policiesNode.fields().forEach { (rawColumn, value) ->
                val column = rawColumn.trim()
                val path = "managedFields.columnPolicyDefaults.$rawColumn"
                if (column.isEmpty()) {
                    throw KeelConfigException(path, "期望 非空列名；实际 空白")
                }
                val policy = value.requireText(path).trim()
                if (policy.isEmpty()) {
                    throw KeelConfigException(path, "期望 非空策略；实际 空白")
                }
                rejectRetiredApplicationIdentifierPolicy(policy, path)
                if (columnPolicyDefaults.keys.any { it.equals(column, ignoreCase = true) }) {
                    throw KeelConfigException(path, "期望 列名唯一；实际 重复 $column")
                }
                columnPolicyDefaults[column] = policy
            }
        }

        return ManagedFieldDefaultsConfig(
            identifierDefaultPolicy = identifierDefaultPolicy,
            columnPolicyDefaults = columnPolicyDefaults,
        )
    }

    private fun rejectRetiredApplicationIdentifierPolicy(value: String, path: String) {
        if (value.equals("identifier.snowflake", ignoreCase = true) || value.equals("snowflake", ignoreCase = true)) {
            throw KeelConfigException(
                path,
                "期望 uuid7 应用侧策略；实际 不支持 $value",
            )
        }
    }

    private fun packageLayoutOf(layout: ArtifactLayoutConfig, name: String): PackageLayout = when (name) {
        "aggregate" -> layout.aggregate
        "aggregateSchema" -> layout.aggregateSchema
        "aggregateRepository" -> layout.aggregateRepository
        "aggregateSharedEnum" -> layout.aggregateSharedEnum
        "designEndpoint" -> layout.designEndpoint
        "designEndpointHandler" -> layout.designEndpointHandler
        "designCommand" -> layout.designCommand
        "designQuery" -> layout.designQuery
        "designCapability" -> layout.designCapability
        "designQueryHandler" -> layout.designQueryHandler
        "designCapabilityHandler" -> layout.designCapabilityHandler
        "designDomainEvent" -> layout.designDomainEvent
        "designDomainEventHandler" -> layout.designDomainEventHandler
        "designIntegrationEvent" -> layout.designIntegrationEvent
        "designIntegrationEventSubscriber" -> layout.designIntegrationEventSubscriber
        "designDomainServicePackage" -> layout.designDomainServicePackage
        else -> error("unknown package layout: $name")
    }

    private fun artifactRuleOf(layout: ArtifactLayoutConfig, name: String): ArtifactLayoutRule = when (name) {
        "designDomainService" -> layout.designDomainService
        "valueObject" -> layout.valueObject
        "valueObjectJsonConverter" -> layout.valueObjectJsonConverter
        else -> error("unknown artifact layout rule: $name")
    }

    private fun normalizeRelativePath(raw: String, path: String): String {
        val value = raw.trim()
        if (value.isEmpty()) {
            throw KeelConfigException(path, "期望 非空仓库相对路径；实际 空白")
        }
        val normalized = value.replace('\\', '/').trim('/')
        val segments = normalized.split('/')
        if (segments.any { it == ".." }) {
            throw KeelConfigException(path, "期望 不包含 .. 的仓库相对路径；实际 $raw")
        }
        val absolute = try {
            val parsed = Path.of(value)
            parsed.isAbsolute || parsed.root != null || value.startsWith("/") || value.startsWith("\\") ||
                // `C:` 与 `C:outside` 是 Windows 盘符相对路径，在任何平台上都不属于仓库相对路径。
                Regex("^[A-Za-z]:").containsMatchIn(value)
        } catch (_: InvalidPathException) {
            false
        }
        if (absolute) {
            throw KeelConfigException(path, "期望 仓库相对路径；实际 绝对路径 $raw")
        }
        if (segments.any { it.isEmpty() }) {
            throw KeelConfigException(path, "期望 规范化的仓库相对路径；实际 $raw")
        }
        return normalized
    }

    private fun validatePackageFragment(value: String, path: String, allowBlank: Boolean = true) {
        if (allowBlank && value.isBlank()) {
            return
        }
        try {
            ArtifactLayoutResolver.validatePackageFragment(value, path, allowBlank)
        } catch (failure: IllegalArgumentException) {
            throw KeelConfigException(path, "${failure.message}", failure)
        }
    }

    private fun validateQualifiedName(value: String, path: String) {
        val segments = value.split('.')
        val valid = segments.size >= 2 && segments.all { segment ->
            segment.isNotEmpty() && Character.isJavaIdentifierStart(segment.first()) &&
                segment.drop(1).all(Character::isJavaIdentifierPart)
        }
        if (!valid) {
            throw KeelConfigException(path, "期望 完整限定名；实际 $value")
        }
    }

    private fun toKotlinMap(node: JsonNode): Map<String, Any?> {
        val result = linkedMapOf<String, Any?>()
        node.fields().forEach { (key, value) -> result[key] = toKotlinValue(value) }
        return result
    }

    private fun toKotlinValue(node: JsonNode): Any? = when {
        node.isObject -> toKotlinMap(node)
        node.isArray -> node.map(::toKotlinValue)
        node.isTextual -> node.textValue()
        node.isBoolean -> node.booleanValue()
        node.isIntegralNumber -> node.longValue().let { value ->
            if (value in Int.MIN_VALUE..Int.MAX_VALUE) value.toInt() else value
        }
        node.isFloatingPointNumber -> node.doubleValue()
        node.isNull -> null
        else -> node.asText()
    }
}

/**
 * YAML 1.2 core schema 的隐式类型：只有 `true/false` 是布尔，`yes/on/off/no` 保持字符串。
 * Jackson 的 YAML 解析器沿用 SnakeYAML 的 1.1 resolver，无法通过配置切换，因此单独解析一次取值。
 */
private class Yaml12CoreResolver : Resolver() {
    override fun addImplicitResolvers() {
        addImplicitResolver(Tag.BOOL, BOOL, "tTfF", 10)
        addImplicitResolver(Tag.INT, INT, "-+0123456789", 50)
        addImplicitResolver(Tag.FLOAT, FLOAT, "-+0123456789.", 60)
        addImplicitResolver(Tag.NULL, NULL, "~nN\u0000", 10)
        addImplicitResolver(Tag.NULL, EMPTY, null, 10)
    }

    private companion object {
        private val BOOL = Pattern.compile("^(?:true|True|TRUE|false|False|FALSE)$")
        private val INT = Pattern.compile("^(?:[-+]?[0-9]+|0o[0-7]+|0x[0-9a-fA-F]+)$")
        private val FLOAT = Pattern.compile(
            "^(?:[-+]?(?:\\.[0-9]+|[0-9]+(?:\\.[0-9]*)?)(?:[eE][-+]?[0-9]+)?" +
                "|[-+]?\\.(?:inf|Inf|INF)|\\.(?:nan|NaN|NAN))$",
        )
        private val NULL = Pattern.compile("^(?:~|null|Null|NULL| )$")
        private val EMPTY = Pattern.compile("^$")
    }
}
