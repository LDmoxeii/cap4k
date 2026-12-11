package com.only4.keel.plugin.pipeline.generator.flow

import com.only4.keel.plugin.pipeline.json.PipelineJson
import java.nio.charset.StandardCharsets
import java.security.MessageDigest

internal data class PlannedFlowDetail(
    val id: String,
    val jsonContent: String,
    val architectureJsonContent: String,
)

internal data class PlannedFlowEntry(
    val slug: String,
    val jsonContent: String,
    val architectureJsonContent: String,
    val details: List<PlannedFlowDetail>,
    val indexEntry: FlowIndexEntryPayload,
)

internal data class PlannedFlowSet(
    val entries: List<PlannedFlowEntry>,
    val indexJsonContent: String,
)

internal data class FlowIndexEntryPayload(
    val entryId: String,
    val entryType: String,
    val json: String,
    val architecture: String,
    val nodeCount: Int,
    val edgeCount: Int,
    val detailCount: Int,
)

internal data class FlowSkippedEntryPayload(
    val reason: String,
    val entryId: String? = null,
)

internal data class FlowIndexPayload(
    val flows: List<FlowIndexEntryPayload>,
    val skipped: List<FlowSkippedEntryPayload>,
)

internal data class FlowEntryRefPayload(
    val id: String,
    val label: String,
)

internal data class FlowNodePayload(
    val id: String,
    val label: String,
    val role: String,
    val detail: String? = null,
)

internal data class FlowEdgePayload(
    val from: String,
    val to: String,
    val kind: String,
)

internal data class FlowDetailRefPayload(
    val id: String,
    val label: String,
)

internal data class FlowPayload(
    val entry: FlowEntryRefPayload,
    val trigger: String,
    val nodes: List<FlowNodePayload>,
    val edges: List<FlowEdgePayload>,
    val details: List<FlowDetailRefPayload>,
    val digest: String? = null,
)

internal data class FlowDetailNodePayload(
    val id: String,
    val label: String,
    val type: String,
)

internal data class FlowDetailPayload(
    val id: String,
    val entryId: String,
    val from: String,
    val to: String,
    val nodes: List<FlowDetailNodePayload>,
    val edges: List<FlowEdgePayload>,
    val digest: String? = null,
)

private val flowJsonMapper = PipelineJson.newMapper()
private val flowJsonWriter = PipelineJson.prettyWriter(flowJsonMapper)

internal fun renderFlowJson(payload: FlowPayload): String {
    val digest = digestOf(flowJsonWriter.writeValueAsString(payload.copy(digest = null)))
    return flowJsonWriter.writeValueAsString(payload.copy(digest = digest))
}

internal fun renderFlowDetailJson(payload: FlowDetailPayload): String {
    val digest = digestOf(flowJsonWriter.writeValueAsString(payload.copy(digest = null)))
    return flowJsonWriter.writeValueAsString(payload.copy(digest = digest))
}

internal fun renderFlowIndexJson(payload: FlowIndexPayload): String =
    flowJsonWriter.writeValueAsString(payload)

internal fun renderArchifyCandidate(candidate: Map<String, Any?>): String {
    val ordered = linkedMapOf<String, Any?>()
    ordered["schema_version"] = candidate.getValue("schema_version")
    ordered["diagram_type"] = candidate.getValue("diagram_type")
    ordered["meta"] = candidate.getValue("meta")
    candidate["layout"]?.let { ordered["layout"] = it }
    ordered["components"] = candidate.getValue("components")
    val connections = candidate["connections"]
    if (connections != null) {
        ordered["connections"] = connections
    }
    return flowJsonWriter.writeValueAsString(ordered)
}

private fun digestOf(content: String): String {
    val digest = MessageDigest.getInstance("SHA-256")
        .digest(content.toByteArray(StandardCharsets.UTF_8))
        .joinToString("") { byte -> "%02x".format(byte) }
    return "sha256:$digest"
}
