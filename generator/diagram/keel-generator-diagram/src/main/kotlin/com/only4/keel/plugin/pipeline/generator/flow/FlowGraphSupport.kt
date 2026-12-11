package com.only4.keel.plugin.pipeline.generator.flow

import com.only4.keel.plugin.pipeline.api.AnalysisEdgeModel
import com.only4.keel.plugin.pipeline.api.AnalysisGraphModel
import com.only4.keel.plugin.pipeline.api.AnalysisNodeModel
import java.nio.charset.StandardCharsets
import java.security.MessageDigest

internal data class ProjectedFlowEdge(
    val fromId: String,
    val toId: String,
    val type: String,
    val rawPaths: List<List<AnalysisEdgeModel>>,
) {
    val hasHiddenPath: Boolean
        get() = rawPaths.any { path -> path.size > 1 }
}

internal data class CausalProjection(
    val edges: List<ProjectedFlowEdge>,
    val entryNodeIds: Set<String>,
    val skippedEntryIds: Set<String>,
)

private data class ProjectedEdgeKey(
    val fromId: String,
    val toId: String,
    val type: String,
)

private data class RawEdgeKey(
    val fromId: String,
    val toId: String,
    val type: String,
    val label: String?,
)

private val flowNodeComparator = compareBy<AnalysisNodeModel> { it.id }
private val causalEdgeComparator = compareBy<AnalysisEdgeModel> { it.fromId }
    .thenBy { it.toId }
    .thenBy { it.type }
    .thenBy { it.label.orEmpty() }
private val rawPathComparator = Comparator<List<AnalysisEdgeModel>> { left, right ->
    val leftSignature = left.joinToString("\u0000") { edge -> pathKey(edge) }
    val rightSignature = right.joinToString("\u0000") { edge -> pathKey(edge) }
    leftSignature.compareTo(rightSignature)
}

private const val CommandToCommandHandler = "CommandToCommandHandler"
private const val CommandHandlerToEntityMethod = "CommandHandlerToEntityMethod"
private const val CommandToEntityMethod = "CommandToEntityMethod"
private const val EntityMethodToEntityMethod = "EntityMethodToEntityMethod"
private const val EntityMethodToDomainEvent = "EntityMethodToDomainEvent"
private const val DomainEventToHandler = "DomainEventToHandler"
private const val DomainEventHandlerToCommand = "DomainEventHandlerToCommand"
private const val DomainEventToIntegrationEvent = "DomainEventToIntegrationEvent"
private const val IntegrationEventToHandler = "IntegrationEventToHandler"
private const val IntegrationEventHandlerToCommand = "IntegrationEventHandlerToCommand"

private val rawCausalEdgeTypes = setOf(
    CommandToCommandHandler,
    CommandHandlerToEntityMethod,
    CommandToEntityMethod,
    EntityMethodToEntityMethod,
    EntityMethodToDomainEvent,
    DomainEventToHandler,
    DomainEventHandlerToCommand,
    DomainEventToIntegrationEvent,
    IntegrationEventToHandler,
    IntegrationEventHandlerToCommand,
)

private val visibleBusinessNodeTypes = setOf(
    "command",
    "domainevent",
    "integrationevent",
)

private val hiddenCausalNodeTypes = setOf(
    "commandhandler",
    "domaineventhandler",
    "integrationeventhandler",
    "entitymethod",
)

private val explicitCommandTriggerRoles = mapOf(
    "ControllerMethodToCommand" to "controllermethod",
    "EndpointHttpBindingToCommand" to "endpointhttpbinding",
    "EndpointRpcProviderBindingToCommand" to "endpointrpcproviderbinding",
    "TemporalTriggerMethodToCommand" to "temporaltriggermethod",
)

internal fun buildPlannedFlows(graph: AnalysisGraphModel): PlannedFlowSet {
    val nodesById = linkedMapOf<String, AnalysisNodeModel>()
    graph.nodes
        .sortedWith(flowNodeComparator)
        .forEach { node -> nodesById.putIfAbsent(node.id, node) }

    val projection = projectCausalGraph(nodesById, graph.edges)
    val entryNodes = selectRootEntryNodes(nodesById, projection.entryNodeIds, projection.edges)
    val usedSlugs = linkedSetOf<String>()

    val plannedEntries = entryNodes.map { entry ->
        val reachable = collectReachableEdges(entry.id, projection.edges)
        val slug = slugify(entry.id, usedSlugs)
        val details = reachable
            .filter(ProjectedFlowEdge::hasHiddenPath)
            .map { edge -> edge.toDetail(entry.id, nodesById) }
        val payload = buildFlowPayload(entry, reachable, details, nodesById)

        PlannedFlowEntry(
            slug = slug,
            jsonContent = renderFlowJson(payload),
            architectureJsonContent = renderArchifyCandidate(
                ArchifyCandidateMapper.flowCandidate(slug, payload),
            ),
            details = details.map { detail ->
                PlannedFlowDetail(
                    id = detail.detailId,
                    jsonContent = renderFlowDetailJson(detail.payload),
                    architectureJsonContent = renderArchifyCandidate(
                        ArchifyCandidateMapper.detailCandidate(detail.detailId, detail.payload),
                    ),
                )
            },
            indexEntry = FlowIndexEntryPayload(
                entryId = payload.entry.id,
                entryType = entry.type,
                json = "$slug.json",
                architecture = "$slug.architecture.json",
                nodeCount = payload.nodes.size,
                edgeCount = payload.edges.size,
                detailCount = payload.details.size,
            ),
        )
    }

    val skipped = projection.skippedEntryIds
        .sorted()
        .map { entryId -> FlowSkippedEntryPayload(reason = "not-a-command-entry", entryId = entryId) }

    return PlannedFlowSet(
        entries = plannedEntries,
        indexJsonContent = renderFlowIndexJson(
            FlowIndexPayload(
                flows = plannedEntries.map(PlannedFlowEntry::indexEntry),
                skipped = skipped,
            ),
        ),
    )
}

internal fun projectCausalGraph(
    nodesById: Map<String, AnalysisNodeModel>,
    edges: List<AnalysisEdgeModel>,
): CausalProjection {
    edges.filter(::isPotentialCausalRelationshipType).forEach { edge ->
        require(edge.fromId in nodesById) {
            "Flow causal relationship '${edge.type}' references missing fromId '${edge.fromId}'"
        }
        require(edge.toId in nodesById) {
            "Flow causal relationship '${edge.type}' references missing toId '${edge.toId}'"
        }
    }

    val rawEdges = edges
        .filter { edge -> isCausalEdge(edge, nodesById) }
        .distinctBy { RawEdgeKey(it.fromId, it.toId, it.type, it.label) }
        .sortedWith(causalEdgeComparator)

    val outgoingByNode = rawEdges.groupBy(AnalysisEdgeModel::fromId)
    val allOutgoingByNode = edges.groupBy(AnalysisEdgeModel::fromId)
    val entryNodeIds = nodesById.values
        .asSequence()
        .filter { node ->
            node.type.lowercase() == "integrationevent" ||
                isConcreteCommandEntry(node, nodesById, outgoingByNode[node.id].orEmpty())
        }
        .map(AnalysisNodeModel::id)
        .toSortedSet()
    val visibleNodeIds = nodesById.values
        .asSequence()
        .filter { node -> node.id in entryNodeIds || node.type.lowercase() in visibleBusinessNodeTypes }
        .map(AnalysisNodeModel::id)
        .toSet()

    val rawPathsByEdge = linkedMapOf<ProjectedEdgeKey, MutableList<List<AnalysisEdgeModel>>>()
    visibleNodeIds.sorted().forEach { sourceId ->
        val sourceNode = requireNotNull(nodesById[sourceId])

        fun expand(path: List<AnalysisEdgeModel>, visitedHidden: Set<String>) {
            val terminalEdge = path.last()
            val targetNode = requireNotNull(nodesById[terminalEdge.toId])
            if (targetNode.id in visibleNodeIds) {
                val projectedType = if (path.size == 1) {
                    terminalEdge.type
                } else {
                    projectedEdgeType(sourceNode, targetNode)
                }
                rawPathsByEdge
                    .getOrPut(ProjectedEdgeKey(sourceNode.id, targetNode.id, projectedType)) { mutableListOf() }
                    .add(path)
                return
            }

            val targetRole = canonicalRole(targetNode.type)
            if (targetRole !in hiddenCausalNodeTypes || targetNode.id in visitedHidden) {
                return
            }
            val nextVisited = visitedHidden + targetNode.id
            outgoingByNode[targetNode.id].orEmpty().forEach { edge ->
                expand(path + edge, nextVisited)
            }
        }

        outgoingByNode[sourceId].orEmpty().forEach { edge ->
            expand(listOf(edge), emptySet())
        }
    }

    val projectedEdges = rawPathsByEdge
        .map { (key, paths) ->
            ProjectedFlowEdge(
                fromId = key.fromId,
                toId = key.toId,
                type = key.type,
                rawPaths = paths
                    .distinctBy { path -> path.joinToString("\u0000") { edge -> pathKey(edge) } }
                    .sortedWith(rawPathComparator),
            )
        }
        .sortedWith(compareBy<ProjectedFlowEdge> { it.fromId }.thenBy { it.toId }.thenBy { it.type })

    val skippedEntryIds = nodesById.values
        .asSequence()
        .filter { node -> node.id !in entryNodeIds }
        .filter(::isPotentialEntryNode)
        .filter { node -> allOutgoingByNode[node.id].orEmpty().isNotEmpty() }
        .map(AnalysisNodeModel::id)
        .toSortedSet()

    return CausalProjection(
        edges = projectedEdges,
        entryNodeIds = entryNodeIds,
        skippedEntryIds = skippedEntryIds,
    )
}

private fun selectRootEntryNodes(
    nodesById: Map<String, AnalysisNodeModel>,
    entryNodeIds: Set<String>,
    edges: List<ProjectedFlowEdge>,
): List<AnalysisNodeModel> {
    val nodesWithUpstream = edges.map(ProjectedFlowEdge::toId).toSet()
    val nodesWithOutgoing = edges.map(ProjectedFlowEdge::fromId).toSet()

    return entryNodeIds
        .asSequence()
        .filterNot { it in nodesWithUpstream }
        .filter { it in nodesWithOutgoing }
        .map { entryId -> requireNotNull(nodesById[entryId]) }
        .sortedWith(flowNodeComparator)
        .toList()
}

private fun collectReachableEdges(
    entryId: String,
    edges: List<ProjectedFlowEdge>,
): List<ProjectedFlowEdge> {
    val adjacency = edges.groupBy(ProjectedFlowEdge::fromId)
    val visitedNodes = linkedSetOf(entryId)
    val visitedEdges = linkedSetOf<ProjectedEdgeKey>()
    val queue = ArrayDeque<String>()
    queue.addLast(entryId)

    while (queue.isNotEmpty()) {
        val current = queue.removeFirst()
        adjacency[current].orEmpty().forEach { edge ->
            if (visitedEdges.add(ProjectedEdgeKey(edge.fromId, edge.toId, edge.type))) {
                if (visitedNodes.add(edge.toId)) {
                    queue.addLast(edge.toId)
                }
            }
        }
    }

    return edges
        .filter { edge -> ProjectedEdgeKey(edge.fromId, edge.toId, edge.type) in visitedEdges }
        .sortedWith(compareBy<ProjectedFlowEdge> { it.fromId }.thenBy { it.toId }.thenBy { it.type })
}

private data class BuiltDetail(
    val detailId: String,
    val type: String,
    val payload: FlowDetailPayload,
)

private fun ProjectedFlowEdge.toDetail(
    entryId: String,
    nodesById: Map<String, AnalysisNodeModel>,
): BuiltDetail {
    val detailId = detailId(entryId, fromId, toId, type)
    val nodeIds = linkedSetOf<String>()
    val detailEdges = mutableListOf<AnalysisEdgeModel>()
    rawPaths.forEach { path ->
        nodeIds.add(fromId)
        nodeIds.add(toId)
        path.forEach { edge ->
            nodeIds.add(edge.fromId)
            nodeIds.add(edge.toId)
            detailEdges.add(edge)
        }
    }

    val nodes = nodeIds
        .sorted()
        .map { nodeId ->
            val node = requireNotNull(nodesById[nodeId]) {
                "Flow detail '$detailId' references missing node '$nodeId'"
            }
            FlowDetailNodePayload(
                id = node.id,
                label = nodeLabel(node),
                type = node.type,
            )
        }
    val edges = detailEdges
        .sortedWith(causalEdgeComparator)
        .map { edge -> FlowEdgePayload(from = edge.fromId, to = edge.toId, kind = edge.type) }

    return BuiltDetail(
        detailId = detailId,
        type = type,
        payload = FlowDetailPayload(
            id = detailId,
            entryId = entryId,
            from = fromId,
            to = toId,
            nodes = nodes,
            edges = edges,
        ),
    )
}

private fun buildFlowPayload(
    entry: AnalysisNodeModel,
    reachable: List<ProjectedFlowEdge>,
    details: List<BuiltDetail>,
    nodesById: Map<String, AnalysisNodeModel>,
): FlowPayload {
    val detailByEdge = details.associateBy { detail ->
        ProjectedEdgeKey(detail.payload.from, detail.payload.to, detail.type)
    }
    val nodeIds = linkedSetOf<String>()
    nodeIds.add(entry.id)
    reachable.forEach { edge ->
        nodeIds.add(edge.fromId)
        nodeIds.add(edge.toId)
    }
    val nodes = nodeIds
        .sorted()
        .map { nodeId ->
            val node = requireNotNull(nodesById[nodeId]) {
                "Flow entry '${entry.id}' references missing node '$nodeId'"
            }
            FlowNodePayload(
                id = nodeId,
                label = nodeLabel(node),
                role = if (nodeId == entry.id) "trigger" else flowRole(node),
            )
        }

    val edges = mutableListOf<FlowEdgePayload>()
    val detailRefs = mutableListOf<FlowDetailRefPayload>()
    reachable.forEach { edge ->
        val detail = detailByEdge[ProjectedEdgeKey(edge.fromId, edge.toId, edge.type)]
        if (detail == null) {
            edges.add(FlowEdgePayload(from = edge.fromId, to = edge.toId, kind = edge.type))
        } else {
            val detailNodeId = "detail-${detail.detailId}"
            edges.add(FlowEdgePayload(from = edge.fromId, to = detailNodeId, kind = "detail"))
            edges.add(FlowEdgePayload(from = detailNodeId, to = edge.toId, kind = "detail"))
            detailRefs.add(FlowDetailRefPayload(id = detail.detailId, label = "处理细节"))
        }
    }

    val detailNodes = details.map { detail ->
        FlowNodePayload(
            id = "detail-${detail.detailId}",
            label = "处理细节",
            role = "detail",
            detail = detail.detailId,
        )
    }

    return FlowPayload(
        entry = FlowEntryRefPayload(id = entry.id, label = nodeLabel(entry)),
        trigger = triggerOf(entry),
        nodes = (nodes + detailNodes).sortedBy(FlowNodePayload::id),
        edges = edges.sortedWith(compareBy<FlowEdgePayload> { it.from }.thenBy { it.to }.thenBy { it.kind }),
        details = detailRefs,
    )
}

private fun flowRole(node: AnalysisNodeModel): String =
    when (node.type.lowercase()) {
        "command" -> "command"
        "domainevent" -> "domain_event"
        "integrationevent" -> "integration_event"
        else -> "trigger"
    }

private fun triggerOf(node: AnalysisNodeModel): String =
    when (canonicalRole(node.type)) {
        "temporaltriggermethod" -> "temporal"
        "controllermethod", "endpointhttpbinding" -> "http"
        "endpointrpcproviderbinding" -> "rpc"
        "integrationevent" -> "event"
        else -> error("Unsupported flow entry type: ${node.type}")
    }

private fun nodeLabel(node: AnalysisNodeModel): String =
    node.name.ifBlank { node.fullName.ifBlank { node.id } }

private fun detailId(entryId: String, fromId: String, toId: String, type: String): String {
    val digest = MessageDigest.getInstance("SHA-256")
        .digest("$entryId|$fromId|$toId|$type".toByteArray(StandardCharsets.UTF_8))
        .joinToString("") { byte -> "%02x".format(byte) }
    return digest.take(12)
}

private fun pathKey(edge: AnalysisEdgeModel): String =
    "${edge.fromId}\u0001${edge.toId}\u0001${edge.type}\u0001${edge.label.orEmpty()}"

private fun isPotentialCausalRelationshipType(edge: AnalysisEdgeModel): Boolean =
    edge.type in rawCausalEdgeTypes || edge.type in explicitCommandTriggerRoles

private fun isCausalEdge(
    edge: AnalysisEdgeModel,
    nodesById: Map<String, AnalysisNodeModel>,
): Boolean {
    if (edge.type in rawCausalEdgeTypes) {
        return true
    }
    return isExplicitCommandTriggerRelationship(edge, nodesById)
}

private fun isConcreteCommandEntry(
    node: AnalysisNodeModel,
    nodesById: Map<String, AnalysisNodeModel>,
    outgoing: List<AnalysisEdgeModel>,
): Boolean = isPotentialEntryNode(node) && outgoing.any { edge ->
    isExplicitCommandTriggerRelationship(edge, nodesById, node)
}

private fun isExplicitCommandTriggerRelationship(
    edge: AnalysisEdgeModel,
    nodesById: Map<String, AnalysisNodeModel>,
    sourceNode: AnalysisNodeModel? = nodesById[edge.fromId],
): Boolean {
    val requiredSourceRole = explicitCommandTriggerRoles[edge.type] ?: return false
    val source = sourceNode ?: return false
    val target = nodesById[edge.toId] ?: return false
    return canonicalRole(source.type) == requiredSourceRole && target.type.lowercase() == "command"
}

private fun canonicalRole(value: String): String = value
    .asSequence()
    .filter(Char::isLetterOrDigit)
    .joinToString("")
    .lowercase()

private fun isPotentialEntryNode(node: AnalysisNodeModel): Boolean {
    val type = canonicalRole(node.type)
    return type.isNotBlank() &&
        "sender" !in type &&
        type !in visibleBusinessNodeTypes &&
        type !in hiddenCausalNodeTypes &&
        type !in excludedEntryNodeTypes
}

private val excludedEntryNodeTypes = setOf(
    "aggregate",
    "query",
    "queryhandler",
    "capability",
    "capabilityhandler",
    "validator",
)

private fun projectedEdgeType(
    from: AnalysisNodeModel,
    to: AnalysisNodeModel,
): String = "${projectionRole(from)}To${projectionRole(to)}"

private fun projectionRole(node: AnalysisNodeModel): String =
    when (node.type.lowercase()) {
        "command" -> "Command"
        "domainevent" -> "DomainEvent"
        "integrationevent" -> "IntegrationEvent"
        else -> node.type
            .split(Regex("[^A-Za-z0-9]+"))
            .filter(String::isNotBlank)
            .joinToString("") { token -> token.replaceFirstChar(Char::uppercaseChar) }
            .ifBlank { "Entry" }
    }

private fun slugify(text: String, used: MutableSet<String>): String {
    val base = text
        .lowercase()
        .split(Regex("[^a-z0-9]+"))
        .filter(String::isNotBlank)
        .joinToString("-")
        .take(80)
        .trim('-')
        .ifEmpty { "entry" }
    var slug = base
    var suffix = 2
    while (!used.add(slug)) {
        slug = "$base-$suffix"
        suffix += 1
    }
    return slug
}
