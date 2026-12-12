package com.only4.keel.plugin.pipeline.source.ir

import com.fasterxml.jackson.databind.JsonNode
import com.fasterxml.jackson.databind.node.ArrayNode
import com.fasterxml.jackson.databind.node.ObjectNode
import com.only4.keel.plugin.pipeline.api.AggregateElementSnapshot
import com.only4.keel.plugin.pipeline.api.ArtifactSelectionModel
import com.only4.keel.plugin.pipeline.api.DesignElementSnapshot
import com.only4.keel.plugin.pipeline.api.AgentSnapshotStatus
import com.only4.keel.plugin.pipeline.api.AnalyzerAggregateStructurePartition
import com.only4.keel.plugin.pipeline.api.AnalyzerDesignProjectionPartition
import com.only4.keel.plugin.pipeline.api.AnalyzerGraphPartition
import com.only4.keel.plugin.pipeline.api.AnalyzerPartitionDiagnostic
import com.only4.keel.plugin.pipeline.api.AnalyzerSnapshot
import com.only4.keel.plugin.pipeline.api.AnalyzerSourceIdentity
import com.only4.keel.plugin.pipeline.api.analyzerSourceIdentity
import com.only4.keel.plugin.pipeline.api.IrEdgeSnapshot
import com.only4.keel.plugin.pipeline.api.IrNodeSnapshot
import com.only4.keel.plugin.pipeline.api.PipelineBoundaryAuthorities
import com.only4.keel.plugin.pipeline.api.PipelineBoundaryKind
import com.only4.keel.plugin.pipeline.api.PipelineCapabilityBoundary
import com.only4.keel.plugin.pipeline.api.PipelineCapabilityDescriptor
import com.only4.keel.plugin.pipeline.api.PipelineCapabilityKind
import com.only4.keel.plugin.pipeline.api.PipelineExecutionLane
import com.only4.keel.plugin.pipeline.api.PipelineInputRequirement
import com.only4.keel.plugin.pipeline.api.PipelinePublicTasks
import com.only4.keel.plugin.pipeline.api.ProjectConfig
import com.only4.keel.plugin.pipeline.api.SemanticFieldSnapshot
import com.only4.keel.plugin.pipeline.api.SourceProvider
import com.only4.keel.plugin.pipeline.json.PipelineJson
import java.io.File
import java.security.MessageDigest

class IrAnalysisSourceProvider : SourceProvider {
    private val objectMapper = PipelineJson.newMapper()
    override val id: String = "ir-analysis"
    override val descriptor: PipelineCapabilityDescriptor = PipelineCapabilityDescriptor.builtIn(
        providerId = id,
        displayName = "IR Analysis Source",
        kind = PipelineCapabilityKind.SOURCE,
        module = "keel-generator-source-ir-analysis",
        tacticalCarriers = listOf(
            "Raw Analysis Graph Evidence",
            "Graph Trigger Families: Actor, Event, Time",
            "Graph Actor Detectors: Spring HTTP Controller Method, Typed Endpoint MVC Binding",
            "Graph Event Detector: Inbound Integration Event",
            "Graph Time Detector: Spring @Scheduled Method",
            "Normalized Design Projection Evidence",
            "Aggregate Structure Evidence",
        ),
        executionLanes = listOf(PipelineExecutionLane.ANALYSIS),
        tasks = listOf(PipelinePublicTasks.ANALYSIS_PLAN, PipelinePublicTasks.ANALYSIS_GENERATE),
        inputRequirements = listOf(
            PipelineInputRequirement(
                id = "ir-analysis-input",
                configurationPaths = listOf("analysis.inputDirs"),
            ),
        ),
        boundaries = listOf(
            PipelineCapabilityBoundary(PipelineBoundaryKind.INPUT, PipelineBoundaryAuthorities.PROJECT_INPUT),
            PipelineCapabilityBoundary(PipelineBoundaryKind.GENERATION, PipelineBoundaryAuthorities.PIPELINE_SOURCE),
            PipelineCapabilityBoundary(PipelineBoundaryKind.ANALYZER, PipelineBoundaryAuthorities.ANALYZER_OBSERVATION),
        ),
    )

    override fun localInputPaths(config: ProjectConfig): List<String> =
        config.analysis.inputDirs
            .map(String::trim)
            .filter(String::isNotEmpty)
            .distinct()
            .sorted()

    override fun collect(config: ProjectConfig): AnalyzerSnapshot {
        val inputDirs = localInputPaths(config)
        require(inputDirs.isNotEmpty()) { "ir-analysis source requires at least one inputDirs entry." }

        val projectDir = config.analysis.projectDir
        val sources = inputDirs.map { inputDir -> analyzerSourceIdentity(inputDir, projectDir) }
        val nodesById = linkedMapOf<String, IrNodeSnapshot>()
        val nodeSources = linkedMapOf<String, String>()
        val edgeKeys = linkedSetOf<EdgeKey>()
        val edgeSources = linkedMapOf<EdgeKey, String>()
        val graphDiagnostics = mutableListOf<AnalyzerPartitionDiagnostic>()

        sources.forEach { source ->
            val dir = File(source.inputDir)
            if (!dir.exists() || !dir.isDirectory) {
                graphDiagnostics += diagnostic(
                    partitionId = "graph",
                    source = source,
                    code = "input-dir-unavailable",
                    message = "Analysis input directory is missing or is not a directory.",
                )
                return@forEach
            }

            val nodesFile = File(dir, "nodes.json")
            val relsFile = File(dir, "rels.json")
            val inputNodes = parsePartitionFile(
                partitionId = "graph",
                source = source,
                file = nodesFile,
                required = true,
                diagnostics = graphDiagnostics,
                parser = ::parseNodes,
            ).orEmpty()
            val inputEdges = parsePartitionFile(
                partitionId = "graph",
                source = source,
                file = relsFile,
                required = true,
                diagnostics = graphDiagnostics,
                parser = ::parseEdges,
            ).orEmpty()

            inputNodes.forEach { node ->
                val existing = nodesById[node.id]
                if (existing == null) {
                    nodesById[node.id] = node
                    nodeSources[node.id] = source.id
                } else {
                    if (existing.name != node.name || existing.fullName != node.fullName || existing.type != node.type) {
                        graphDiagnostics += diagnostic(
                            partitionId = "graph",
                            source = source,
                            code = "node-identity-conflict",
                            message = "Node ${node.id} conflicts with source ${nodeSources[node.id]}.",
                        )
                    }
                    nodesById[node.id] = existing
                }
            }
            inputEdges.forEach { edge ->
                val key = EdgeKey(edge.fromId, edge.toId, edge.type, edge.label)
                edgeKeys += key
                edgeSources.putIfAbsent(key, source.id)
            }

        }

        val invalidEndpointBindingIds = linkedSetOf<String>()
        nodesById.values
            .filter { node -> node.type.equals(ENDPOINT_HTTP_BINDING_NODE_TYPE, ignoreCase = true) }
            .forEach { node ->
                val operationName = node.id.takeIf { it.startsWith(ENDPOINT_HTTP_BINDING_NODE_PREFIX) }
                    ?.removePrefix(ENDPOINT_HTTP_BINDING_NODE_PREFIX)
                    ?.trim()
                    ?.takeIf(String::isNotEmpty)
                if (operationName == null) {
                    val sourceId = nodeSources[node.id]
                    graphDiagnostics += AnalyzerPartitionDiagnostic(
                        id = diagnosticId(
                            "graph",
                            sourceId ?: "merged",
                            "endpoint-binding-provenance-${stableCodeSuffix(node.id)}",
                        ),
                        sourceId = sourceId,
                        message = "Endpoint HTTP binding ${node.id} does not expose an operation name in its structural identity.",
                    )
                    invalidEndpointBindingIds += node.id
                }
            }
        invalidEndpointBindingIds.forEach { nodeId ->
            nodesById.remove(nodeId)
            nodeSources.remove(nodeId)
        }
        edgeKeys.filter { edge ->
            edge.fromId in invalidEndpointBindingIds || edge.toId in invalidEndpointBindingIds
        }.forEach { edge ->
            edgeKeys.remove(edge)
            edgeSources.remove(edge)
        }

        val nodeIds = nodesById.keys
        edgeKeys.forEach { edge ->
            val missingEndpoints = listOf(edge.fromId, edge.toId).filterNot(nodeIds::contains)
            if (missingEndpoints.isNotEmpty()) {
                val source = sources.firstOrNull { it.id == edgeSources[edge] }
                graphDiagnostics += AnalyzerPartitionDiagnostic(
                    id = diagnosticId("graph", edgeSources[edge] ?: "merged", "missing-edge-endpoint"),
                    sourceId = edgeSources[edge],
                    message = "Relationship ${edge.fromId} -> ${edge.toId} references missing endpoint(s): ${missingEndpoints.joinToString()}.",
                )
            }
        }

        return AnalyzerSnapshot(
            graph = AnalyzerGraphPartition(
                status = partitionStatus(graphDiagnostics),
                sources = sources,
                diagnostics = graphDiagnostics.distinctBy(AnalyzerPartitionDiagnostic::id).sortedBy(AnalyzerPartitionDiagnostic::id),
                nodes = nodesById.values.sortedBy(IrNodeSnapshot::id),
                relationships = edgeKeys.map { edge ->
                    IrEdgeSnapshot(edge.fromId, edge.toId, edge.type, edge.label)
                }.sortedWith(compareBy({ it.fromId }, { it.toId }, { it.type }, { it.label.orEmpty() })),
            ),
            designProjection = AnalyzerDesignProjectionPartition(
                status = AgentSnapshotStatus.UNAVAILABLE,
                sources = emptyList(),
            ),
            aggregateStructure = AnalyzerAggregateStructurePartition(
                status = AgentSnapshotStatus.UNAVAILABLE,
                sources = emptyList(),
            ),
        )
    }

    private fun <T> parsePartitionFile(
        partitionId: String,
        source: AnalyzerSourceIdentity,
        file: File,
        required: Boolean,
        diagnostics: MutableList<AnalyzerPartitionDiagnostic>,
        parser: (File) -> List<T>,
    ): List<T>? {
        if (!file.exists()) {
            if (required) {
                diagnostics += diagnostic(
                    partitionId = partitionId,
                    source = source,
                    code = "missing-${file.nameWithoutExtension}",
                    message = "Required ${file.name} is missing.",
                )
            }
            return null
        }
        return try {
            parser(file)
        } catch (failure: Exception) {
            diagnostics += diagnostic(
                partitionId = partitionId,
                source = source,
                code = "invalid-${file.nameWithoutExtension}",
                message = failure.message.orEmpty()
                    .replace(source.inputDir, source.id)
                    .ifBlank { "${file.name} is invalid." },
            )
            null
        }
    }

    private fun partitionStatus(diagnostics: List<AnalyzerPartitionDiagnostic>): AgentSnapshotStatus =
        if (diagnostics.isEmpty()) AgentSnapshotStatus.OK else AgentSnapshotStatus.INVALID

    private fun stableCodeSuffix(value: String): String = MessageDigest.getInstance("SHA-256")
        .digest(value.toByteArray(Charsets.UTF_8))
        .joinToString("") { byte -> "%02x".format(byte) }
        .take(12)

    private fun diagnostic(
        partitionId: String,
        source: AnalyzerSourceIdentity,
        code: String,
        message: String,
    ): AnalyzerPartitionDiagnostic = AnalyzerPartitionDiagnostic(
        id = diagnosticId(partitionId, source.id, code),
        sourceId = source.id,
        message = message,
    )

    private fun diagnosticId(partitionId: String, sourceId: String, code: String): String =
        "analyzer.$partitionId.$sourceId.$code"

    private fun parseNodes(file: File): List<IrNodeSnapshot> {
        val array = parseRequiredArray(file, "nodes")
        return array.mapIndexed { index, element ->
            val context = "ir-analysis nodes[${index}]"
            val obj = element.objectNodeOrNull()
                ?: throw IllegalArgumentException("$context must be an object")
            val id = obj.requiredString("id", context)
            val normalizedName = obj.stringValue("name").orEmpty().trim().ifBlank { shortNameForId(id) }
            val normalizedFullName = obj.stringValue("fullName").orEmpty().trim().ifBlank { id }
            val normalizedType = obj.stringValue("type").orEmpty().trim().ifBlank { "unknown" }
            IrNodeSnapshot(
                id = id,
                name = normalizedName,
                fullName = normalizedFullName,
                type = normalizedType,
                missingMetadata = obj.stringList("missingMetadata", context),
                metadataOwner = obj.stringValue("metadataOwner")?.trim()?.takeIf(String::isNotEmpty),
            )
        }
    }

    private fun parseEdges(file: File): List<IrEdgeSnapshot> {
        val array = parseRequiredArray(file, "rels")
        return array.mapIndexed { index, element ->
            val context = "ir-analysis rels[${index}]"
            val obj = element.objectNodeOrNull()
                ?: throw IllegalArgumentException("$context must be an object")
            val fromId = obj.requiredString("fromId", context)
            val toId = obj.requiredString("toId", context)
            val type = obj.requiredString("type", context)
            IrEdgeSnapshot(
                fromId = fromId,
                toId = toId,
                type = type,
                label = obj.stringValue("label"),
            )
        }
    }

    private fun parseRequiredArray(file: File, label: String): ArrayNode {
        val root = file.reader(Charsets.UTF_8).use { objectMapper.readTree(it) }
        require(root.isArray) {
            "ir-analysis $label file ${file.path} root must be an array"
        }
        return root as ArrayNode
    }

    private fun shortNameForId(id: String): String {
        val normalized = id.replace('$', '.')
        val byMethod = normalized.substringAfterLast("::", missingDelimiterValue = normalized)
        return byMethod.substringAfterLast('.')
    }

    private companion object {
        const val FLOW_ANALYSIS_CAPABILITY = "Flow Analysis"
        const val ENDPOINT_HTTP_BINDING_NODE_TYPE = "endpointhttpbinding"
        const val ENDPOINT_HTTP_BINDING_NODE_PREFIX = "endpoint-http:"
    }

    private fun JsonNode.objectNodeOrNull(): ObjectNode? = if (isObject) this as ObjectNode else null

    private fun ObjectNode.stringValue(name: String): String? {
        val element = get(name) ?: return null
        return if (element.isValueNode && !element.isNull) element.asText() else null
    }

    private fun ObjectNode.booleanValue(name: String): Boolean? {
        val element = get(name) ?: return null
        return if (element.isBoolean) element.booleanValue() else null
    }

    private fun ObjectNode.requiredString(
        name: String,
        context: String,
    ): String {
        val value = optionalString(name, context)
        if (value.isNullOrBlank()) {
            throw IllegalArgumentException("$context must declare non-blank $name")
        }
        return value.trim()
    }

    private fun ObjectNode.optionalString(
        name: String,
        context: String,
    ): String? {
        val element = get(name) ?: return null
        if (!element.isTextual) {
            throw IllegalArgumentException("$context field '$name' must be a string")
        }
        return element.textValue()
    }

    private fun ObjectNode.optionalBoolean(
        name: String,
        context: String,
    ): Boolean? {
        val element = get(name) ?: return null
        if (!element.isBoolean) {
            throw IllegalArgumentException("$context field '$name' must be a boolean")
        }
        return element.booleanValue()
    }

    private fun ObjectNode.jsonArrayOrNull(
        name: String,
        context: String,
    ): ArrayNode? {
        val element = get(name) ?: return null
        if (!element.isArray) {
            throw IllegalArgumentException("$context field '$name' must be an array")
        }
        return element as ArrayNode
    }

    private fun ObjectNode.stringList(name: String, context: String): List<String> {
        val element = get(name) ?: return emptyList()
        if (!element.isArray) {
            throw IllegalArgumentException("$context field '$name' must be an array")
        }
        return (element as ArrayNode).mapIndexed { index, item ->
            if (!item.isTextual) {
                throw IllegalArgumentException("$context $name[$index] must be a non-blank string")
            }
            item.textValue().trim().also { value ->
                if (value.isEmpty()) {
                    throw IllegalArgumentException("$context $name[$index] must be a non-blank string")
                }
            }
        }
    }
}

private data class EdgeKey(
    val fromId: String,
    val toId: String,
    val type: String,
    val label: String?,
)
