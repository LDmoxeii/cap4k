package com.only4.keel.plugin.pipeline.generator.flow

import java.nio.charset.StandardCharsets
import java.security.MessageDigest

internal object ArchifyCandidateMapper {

    fun flowCandidate(slug: String, payload: FlowPayload): Map<String, Any?> {
        val components = payload.nodes.map { node ->
            val component = linkedMapOf<String, Any?>(
                "id" to archifyId(node.id),
                "type" to archifyType(node.role),
                "label" to node.label,
            )
            if (node.role == "detail") {
                val detailId = requireNotNull(node.detail) {
                    "Flow detail node '${node.id}' is missing its detail reference"
                }
                component["drilldowns"] = listOf(
                    linkedMapOf<String, Any?>(
                        "href" to "$detailId.html",
                        "label" to "处理细节",
                    ),
                )
            }
            component
        }
        val connections = payload.edges.map { edge ->
            linkedMapOf<String, Any?>(
                "from" to archifyId(edge.from),
                "to" to archifyId(edge.to),
                "variant" to "emphasis",
            )
        }
        return linkedMapOf(
            "schema_version" to 1,
            "diagram_type" to "architecture",
            "meta" to linkedMapOf<String, Any?>(
                "title" to payload.entry.label,
                "locale" to "zh-CN",
                "output" to "$slug.html",
                "quality_profile" to "standard",
            ),
            // Archify auto placement is expressed as layout.mode=auto; no pos/size is authored.
            "layout" to linkedMapOf<String, Any?>("mode" to "auto"),
            "components" to components,
            "connections" to connections,
        )
    }

    fun detailCandidate(detailId: String, payload: FlowDetailPayload): Map<String, Any?> {
        val components = payload.nodes.map { node ->
            linkedMapOf<String, Any?>(
                "id" to archifyId(node.id),
                "type" to detailArchifyType(node.type),
                "label" to node.label,
            )
        }
        val connections = payload.edges.map { edge ->
            linkedMapOf<String, Any?>(
                "from" to archifyId(edge.from),
                "to" to archifyId(edge.to),
            )
        }
        return linkedMapOf(
            "schema_version" to 1,
            "diagram_type" to "architecture",
            "meta" to linkedMapOf<String, Any?>(
                "title" to "处理细节",
                "locale" to "zh-CN",
                // Archify drilldown targets must stay in the same directory as the entry HTML.
                "output" to "$detailId.html",
                "quality_profile" to "standard",
            ),
            // Archify auto placement is expressed as layout.mode=auto; no pos/size is authored.
            "layout" to linkedMapOf<String, Any?>("mode" to "auto"),
            "components" to components,
            "connections" to connections,
        )
    }

    private fun archifyType(role: String): String =
        when (role) {
            "trigger" -> "cloud"
            "command", "detail" -> "backend"
            "domain_event", "integration_event" -> "messagebus"
            else -> error("Unsupported flow role: $role")
        }

    private fun detailArchifyType(rawType: String): String =
        when (rawType.lowercase()) {
            "domainevent", "integrationevent" -> "messagebus"
            "controllermethod",
            "temporaltriggermethod",
            "endpointhttpbinding",
            "endpointrpcproviderbinding",
            -> "cloud"
            else -> "backend"
        }

    /**
     * Archify component ids only allow letters, digits, `_` and `-`, and must start with a letter.
     * Analysis node ids use qualified names and `:` separators, so encode them deterministically
     * while preserving the exact raw id in the flow contract.
     */
    private fun archifyId(raw: String): String {
        val cleaned = buildString {
            raw.forEach { character ->
                append(
                    if (character in 'a'..'z' || character in 'A'..'Z' || character in '0'..'9' ||
                        character == '-' || character == '_'
                    ) {
                        character
                    } else {
                        '-'
                    },
                )
            }
        }
        val prefixed = if (cleaned.firstOrNull() in 'a'..'z' || cleaned.firstOrNull() in 'A'..'Z') {
            cleaned
        } else {
            "n-$cleaned"
        }
        if (prefixed == raw) {
            return raw
        }
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(raw.toByteArray(StandardCharsets.UTF_8))
            .joinToString("") { byte -> "%02x".format(byte) }
        return "$prefixed-${digest.take(8)}"
    }
}
