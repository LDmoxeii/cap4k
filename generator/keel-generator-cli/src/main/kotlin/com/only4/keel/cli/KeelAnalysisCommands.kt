package com.only4.keel.cli

import com.fasterxml.jackson.core.JsonToken
import com.fasterxml.jackson.databind.ObjectMapper
import com.fasterxml.jackson.databind.SerializationFeature
import com.fasterxml.jackson.dataformat.yaml.YAMLFactory
import com.only4.keel.analyzer.observe.KotlinObservationSource
import com.only4.keel.analyzer.observe.KotlinStructureObserver
import com.only4.keel.model.loader.FieldType
import com.only4.keel.model.loader.KeelModel
import com.only4.keel.model.loader.KeelModelLoader
import com.only4.keel.plugin.pipeline.api.ArtifactOutputKind
import com.only4.keel.plugin.pipeline.api.ArtifactOrigin
import com.only4.keel.plugin.pipeline.config.KeelConfigLoader
import com.only4.keel.plugin.pipeline.core.KeelRenderer
import com.only4.keel.plugin.pipeline.core.regeneration.Digests
import com.only4.keel.plugin.pipeline.core.regeneration.KeelLock
import com.only4.keel.plugin.pipeline.core.regeneration.KeelLockCodec
import com.only4.keel.plugin.pipeline.core.regeneration.KeelLockException
import com.only4.keel.plugin.pipeline.core.regeneration.KeelPreconditionException
import java.io.PrintStream
import java.nio.file.Files
import java.nio.file.Path
import java.util.LinkedHashMap
import kotlin.io.path.invariantSeparatorsPathString

private val analysisJson = ObjectMapper().enable(SerializationFeature.ORDER_MAP_ENTRIES_BY_KEYS)

internal fun verifyCommand(arguments: List<String>, runningVersion: String, out: PrintStream, err: PrintStream): Int {
    val parsed = analysisArguments("verify", arguments, requireOut = false)
    val report = verifyProject(parsed.projectDir, parsed.pluginJars, runningVersion, parsed.verbose, err)
    val payload = linkedMapOf<String, Any>("drift" to report.drift)
    if (report.conflicts.isNotEmpty()) payload["conflicts"] = report.conflicts
    out.println(json(payload))
    return report.exitCode
}

/** The same read-only verification report consumed by `keel verify` and the Agent drift section. */
data class VerificationReport(
    val drift: List<VerificationDrift>,
    val conflicts: List<String> = emptyList(),
) {
    val exitCode: Int
        get() = when {
            conflicts.isNotEmpty() -> EXIT_CONFLICT
            drift.isNotEmpty() -> EXIT_DRIFT
            else -> EXIT_SUCCESS
        }
}

fun verifyProject(
    project: Path,
    plugins: List<Path>,
    runningVersion: String,
    verbose: Boolean,
    err: PrintStream,
): VerificationReport {
    val projectDir = project.toAbsolutePath().normalize()
    val loaded = KeelConfigLoader.load(projectDir)
    val model = KeelModelLoader.load(loaded.yamlTree, projectDir)
    val lockPath = projectDir.resolve(loaded.config.regeneration.lockFile)
    val lock = KeelLockCodec.read(lockPath)
        ?: throw KeelPreconditionException("$lockPath: keel.lock 不存在；请先执行 keel update")
    val managedPaths = lock.outputsByPath.keys
    val managedSources = managedKotlinSources(projectDir, managedPaths)
    val conflicts = (managedPaths + managedSources).filter { path ->
        val source = projectDir.resolve(path)
        Files.isRegularFile(source) && conflictMarker(Files.readString(source))
    }
    if (conflicts.isNotEmpty()) {
        return VerificationReport(emptyList(), conflicts.sorted())
    }

    if (lock.generatorVersion != runningVersion) {
        throw KeelPreconditionException(
            "keel verify requires generator ${lock.generatorVersion}; current generator is $runningVersion",
        )
    }
    val plan = KeelRenderer(projectDir).plan(loaded.config, plugins)
    val expected = plan.renderedArtifacts
        .filter { it.outputKind == ArtifactOutputKind.CHECKED_IN_SOURCE && it.outputPath !in lock.suppressed }
        .associateBy { it.outputPath }
    val drift = mutableListOf<VerificationDrift>()
    val currentModelDigest = Digests.canonicalModelDigest(model.canonicalYaml())
    if (currentModelDigest != lock.modelDigest) {
        drift += VerificationDrift(
            "model",
            1,
            "signature-mismatch",
            lock.modelDigest,
            currentModelDigest,
        )
    }
    (managedPaths + expected.keys).forEach { path ->
        when {
            path !in expected -> drift += VerificationDrift(path, 1, "extra-element", "not planned", "locked file")
            !Files.isRegularFile(projectDir.resolve(path)) ->
                drift += VerificationDrift(path, 1, "missing-element", "file", "missing")
        }
    }
    managedSources.asSequence()
        .filter { it !in managedPaths && it !in expected.keys && it !in lock.suppressed }
        .forEach { extra ->
            drift += VerificationDrift(extra, 1, "extra-element", "not declared by the model", "unmanaged file")
        }
    if (drift.isEmpty()) {
        drift += compareVerificationIr(projectDir, expected.filterKeys { it.endsWith(".kt") }, verbose, err)
    }
    return VerificationReport(drift.distinct().sortedWith(
        compareBy(VerificationDrift::path, VerificationDrift::line, VerificationDrift::kind, VerificationDrift::expected),
    ))
}

internal fun observeCommand(arguments: List<String>, out: PrintStream): Int {
    val parsed = analysisArguments("observe", arguments, requireOut = true)
    val loaded = KeelConfigLoader.load(parsed.projectDir)
    KeelModelLoader.load(loaded.yamlTree, parsed.projectDir)
    val lock = requireLock(parsed.projectDir.resolve(loaded.config.regeneration.lockFile))
    val sources = managedKotlinSources(parsed.projectDir, lock.outputsByPath.keys).map { relative ->
        val text = Files.readString(parsed.projectDir.resolve(relative))
        KotlinObservationSource(relative, text, conflictMarker(text))
    }
    val graph = KotlinStructureObserver.observe(sources)
    val payload = linkedMapOf<String, Any?>(
        "complete" to graph.complete,
        "nodes" to graph.nodes.map { node ->
            linkedMapOf("id" to node.id, "kind" to node.kind, "sourceFile" to node.sourceFile, "sourceLine" to node.sourceLine)
        },
        "relationships" to graph.relationships.map { relationship ->
            linkedMapOf(
                "from" to relationship.from,
                "to" to relationship.to,
                "kind" to relationship.kind,
                "sourceFile" to relationship.sourceFile,
                "sourceLine" to relationship.sourceLine,
            )
        },
    )
    val target = parsed.outPath!!
    Files.createDirectories(target.toAbsolutePath().normalize().parent)
    Files.writeString(target, json(payload) + "\n")
    out.println("observed graph into $target")
    return EXIT_SUCCESS
}

internal fun evidenceCommand(arguments: List<String>, out: PrintStream): Int {
    val parsed = analysisArguments("evidence", arguments, requireOut = false)
    val layer = parsed.layer ?: throw KeelUsageException("evidence 缺少 --layer l0|l1|l2")
    if (layer !in setOf("l0", "l1", "l2")) throw KeelUsageException("evidence --layer 只支持 l0、l1、l2")
    if (layer == "l2" && parsed.element == null) throw KeelUsageException("evidence --layer l2 缺少 --element <id>")
    val loaded = KeelConfigLoader.load(parsed.projectDir)
    val model = KeelModelLoader.load(loaded.yamlTree, parsed.projectDir)
    val lock = requireLock(parsed.projectDir.resolve(loaded.config.regeneration.lockFile))
    val payload = when (layer) {
        "l0" -> {
            val contexts = model.contexts.keys.sorted()
            boundedEvidence(8192, contexts.size) { retained ->
                linkedMapOf(
                    "modelDigest" to lock.modelDigest,
                    "lockCommit" to lock.modelCommit,
                    "project" to model.project.name,
                    "contexts" to contexts.take(retained),
                    "counts" to linkedMapOf(
                        "aggregates" to model.aggregates.size,
                        "operations" to model.operations.size,
                        "endpoints" to model.endpoints.size,
                        "events" to model.events.size,
                    ),
                )
            }
        }
        "l1" -> {
            val items = evidenceItems(model, parsed.projectDir).map(EvidenceItem::index)
            boundedEvidence(65536, items.size) { retained ->
                linkedMapOf(
                    "modelDigest" to lock.modelDigest,
                    "lockCommit" to lock.modelCommit,
                    "items" to items.take(retained),
                )
            }
        }
        else -> {
            val item = evidenceItems(model, parsed.projectDir).firstOrNull { it.id == parsed.element }
                ?: throw KeelLockException("${parsed.element}: evidence element 不存在")
            val fields = item.fields
            val references = item.references
            val plan = KeelRenderer(parsed.projectDir).plan(loaded.config, parsed.pluginJars)
            val lockedPaths = lock.outputsByPath.keys
            val paths = plan.planItems.asSequence()
                .filter { it.origin == item.origin && it.outputPath in lockedPaths }
                .map { it.outputPath }
                .distinct()
                .sorted()
                .toList()
            boundedEvidence(8192, fields.size + references.size + paths.size) { retained ->
                linkedMapOf(
                    "modelDigest" to lock.modelDigest,
                    "lockCommit" to lock.modelCommit,
                    "element" to item.index(),
                    "fields" to fields.take(retained),
                    "references" to references.take((retained - fields.size).coerceAtLeast(0)),
                    "generatedPaths" to paths.take((retained - fields.size - references.size).coerceAtLeast(0)),
                    "verification" to "lock-backed",
                )
            }
        }
    }
    emitEvidence(parsed, json(payload), out, layer)
    return EXIT_SUCCESS
}

private fun boundedEvidence(
    byteLimit: Int,
    count: Int,
    payload: (Int) -> LinkedHashMap<String, Any?>,
): Map<String, Any?> {
    fun candidate(retained: Int): LinkedHashMap<String, Any?> = payload(retained).apply {
        if (retained < count) {
            put("truncated", true)
            put("omitted", count - retained)
        }
    }
    // Allow for the line terminator on both the file and stdout surfaces.
    fun fits(value: Map<String, Any?>) = json(value).toByteArray(Charsets.UTF_8).size + 2 <= byteLimit
    val complete = candidate(count)
    if (fits(complete)) return complete

    var lower = 0
    var upper = count - 1
    val minimum = candidate(lower)
    if (!fits(minimum)) {
        throw KeelUsageException("evidence 元素标识与定位信息超过 $byteLimit 字节")
    }
    while (lower < upper) {
        val middle = lower + (upper - lower + 1) / 2
        if (fits(candidate(middle))) lower = middle else upper = middle - 1
    }
    return candidate(lower)
}

private fun emitEvidence(parsed: AnalysisArgs, content: String, out: PrintStream, layer: String) {
    if (parsed.stdout) {
        out.println(content)
        return
    }
    val target = parsed.projectDir.resolve("build/keel/evidence/$layer.json")
    Files.createDirectories(target.parent)
    Files.writeString(target, content + "\n")
    out.println("wrote $target")
}

private data class AnalysisArgs(
    val projectDir: Path,
    val pluginJars: List<Path>,
    val outPath: Path?,
    val layer: String?,
    val element: String?,
    val stdout: Boolean,
    val verbose: Boolean,
)

private fun analysisArguments(command: String, arguments: List<String>, requireOut: Boolean): AnalysisArgs {
    var project: String? = null
    var out: String? = null
    var layer: String? = null
    var element: String? = null
    var stdout = false
    var verbose = false
    val plugins = mutableListOf<Path>()
    var index = 0
    while (index < arguments.size) {
        when (val argument = arguments[index]) {
            "--project" -> project = arguments.getOrNull(++index) ?: throw KeelUsageException("$argument 缺少参数值")
            "--out" -> out = arguments.getOrNull(++index) ?: throw KeelUsageException("$argument 缺少参数值")
            "--layer" -> layer = arguments.getOrNull(++index) ?: throw KeelUsageException("$argument 缺少参数值")
            "--element" -> element = arguments.getOrNull(++index) ?: throw KeelUsageException("$argument 缺少参数值")
            "--plugin" -> plugins.add(
                Path.of(arguments.getOrNull(++index) ?: throw KeelUsageException("$argument 缺少参数值"))
                    .toAbsolutePath()
                    .normalize(),
            )
            "--stdout" -> stdout = true
            "--verbose" -> verbose = true
            else -> throw KeelUsageException("unknown argument: $argument")
        }
        index++
    }
    val projectDir = Path.of(project ?: throw KeelUsageException("$command 缺少 --project <dir>")).toAbsolutePath().normalize()
    if (!Files.isDirectory(projectDir)) throw KeelUsageException("--project 目录不存在: $projectDir")
    plugins.forEach { if (!Files.isRegularFile(it)) throw KeelUsageException("--plugin jar 不存在: $it") }
    val outPath = out?.let { Path.of(it).toAbsolutePath().normalize() }
    if (requireOut && outPath == null) throw KeelUsageException("$command 缺少 --out <file>")
    return AnalysisArgs(projectDir, plugins, outPath, layer, element, stdout, verbose)
}

private fun requireLock(path: Path): KeelLock =
    KeelLockCodec.read(path) ?: throw KeelLockException("$path: keel.lock 不存在；请先执行 keel update")

private fun conflictMarker(text: String): Boolean =
    text.lineSequence().any { line -> line.startsWith("<<<<<<< ") || line == "=======" || line.startsWith(">>>>>>> ") }

private fun managedKotlinSources(project: Path, paths: Set<String>): List<String> {
    val roots = paths.map { path -> project.resolve(path).normalize().parent }.distinct()
    return buildSet {
        roots.filter { root -> roots.none { other -> other != root && root.startsWith(other) } }.forEach { root ->
            if (!Files.isDirectory(root)) return@forEach
            Files.walk(root).use { files ->
                files.filter { Files.isRegularFile(it) && it.fileName.toString().endsWith(".kt") }
                    .forEach { add(project.relativize(it).invariantSeparatorsPathString) }
            }
        }
    }.sorted()
}

private data class EvidenceItem(
    val id: String,
    val type: String,
    val name: String,
    val context: String?,
    val path: String,
    val line: Int,
    val fields: List<String>,
    val references: List<String>,
    val origin: ArtifactOrigin,
) {
    fun index(): Map<String, Any?> = linkedMapOf(
        "id" to id,
        "type" to type,
        "name" to name,
        "path" to path,
        "context" to context,
        "line" to line,
    )
}

private fun evidenceItems(model: KeelModel, project: Path): List<EvidenceItem> {
    val locations = evidenceLocations(project, model.sources)
    val result = mutableListOf<EvidenceItem>()
    model.aggregates.forEach { (id, value) ->
        result += modelItem(
            id, "aggregate", value.name, value.context, value.fields.keys,
            value.fields.values.mapNotNull { it.references }, locations,
            ArtifactOrigin.AggregateTable(checkNotNull(value.table)),
        )
    }
    model.operations.forEach { (id, value) ->
        val referencedAggregates = (value.input.values.asSequence() + value.output.values.asSequence())
            .mapNotNull { (it.type as? FieldType.AggregateId)?.aggregate }
            .toList()
        result += modelItem(
            id, "operation", value.name, value.context,
            value.input.keys + value.output.keys, referencedAggregates, locations,
        )
    }
    model.endpoints.forEach { (id, value) -> result += modelItem(id, "endpoint", value.name, value.context, value.input.keys + value.output.keys, listOfNotNull(value.event), locations) }
    model.events.forEach { (id, value) -> result += modelItem(id, "event", value.name, model.aggregates[value.aggregate]?.context, value.fields.keys, listOf(value.aggregate), locations) }
    return result.sortedBy(EvidenceItem::id)
}

private fun modelItem(
    id: String,
    type: String,
    name: String,
    context: String?,
    fields: Collection<String>,
    references: Collection<String>,
    locations: Map<Pair<String, String>, Pair<String, Int>>,
    origin: ArtifactOrigin = ArtifactOrigin.ModelElement("${type}s.$id"),
): EvidenceItem {
    val section = "${type}s"
    val location = locations.getValue(section to id)
    return EvidenceItem(
        "$section.$id", type, name, context, location.first, location.second,
        fields.distinct().sorted(),
        references.filter { it.isNotBlank() }.distinct().sorted(),
        origin,
    )
}

private fun evidenceLocations(project: Path, sources: List<Path>): Map<Pair<String, String>, Pair<String, Int>> {
    val factory = YAMLFactory()
    val sections = setOf("aggregates", "operations", "endpoints", "events")
    return buildMap {
        for (source in sources.sorted()) {
            val path = project.relativize(source).invariantSeparatorsPathString
            factory.createParser(source.toFile()).use { parser ->
                if (parser.nextToken() != JsonToken.START_OBJECT) return@use
                while (parser.nextToken() == JsonToken.FIELD_NAME) {
                    val section = parser.currentName()
                    val valueToken = parser.nextToken()
                    if (section !in sections || valueToken != JsonToken.START_OBJECT) {
                        parser.skipChildren()
                        continue
                    }
                    while (parser.nextToken() == JsonToken.FIELD_NAME) {
                        put(section to parser.currentName(), path to parser.currentTokenLocation().lineNr)
                        parser.nextToken()
                        parser.skipChildren()
                    }
                }
            }
        }
    }
}

private fun json(value: Any): String = analysisJson.writeValueAsString(value)
