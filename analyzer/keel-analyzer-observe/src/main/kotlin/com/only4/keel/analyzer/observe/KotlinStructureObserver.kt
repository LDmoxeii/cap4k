package com.only4.keel.analyzer.observe

import org.treesitter.TSInputEncoding
import org.treesitter.TSNode
import org.treesitter.TSParser
import org.treesitter.TreeSitterKotlin

/** Set [hasConflictMarkers] when the caller independently knows the file is conflicted. */
data class KotlinObservationSource(val sourceFile: String, val text: String, val hasConflictMarkers: Boolean = false)

data class ObservationGraph(
    val complete: Boolean,
    val nodes: List<ObservationNode>,
    val relationships: List<ObservationRelationship>,
)

data class ObservationNode(val id: String, val kind: String, val sourceFile: String, val sourceLine: Int)

data class ObservationRelationship(
    val from: String,
    val to: String,
    val kind: String,
    val sourceFile: String,
    val sourceLine: Int,
)

object KotlinStructureObserver {
    /**
     * Observes top-level and member declarations, their containment and explicit signature type references.
     * No bodies are analyzed and no external symbols are invented. The caller supplies source text and paths;
     * the observer does not discover source files. Paths in the graph are project-relative with one-based lines.
     *
     * A canonical ID replaces a Kotlin qualified name only when it matches exactly one observed declaration.
     * Assigned IDs must remain unique. Overloads and duplicate declarations are identified by source location.
     */
    fun observe(
        sources: Iterable<KotlinObservationSource>,
        canonicalIdsByQualifiedName: Map<String, String> = emptyMap(),
    ): ObservationGraph {
        val ordered = sources.map { it.copy(sourceFile = normalizedPath(it.sourceFile)) }.sortedBy { it.sourceFile }
        require(ordered.zipWithNext().none { (a, b) -> a.sourceFile == b.sourceFile }) {
            "Observation source paths must be unique"
        }
        if (ordered.isEmpty()) return ObservationGraph(true, emptyList(), emptyList())

        val parser = TSParser()
        check(parser.setLanguage(TreeSitterKotlin())) { "Incompatible tree-sitter Kotlin grammar" }
        val files = ordered.map { parseFile(parser, it) }
        val declarations = files.flatMap { it.declarations }
        val byName = declarations.groupBy { it.qualifiedName }
        val types = declarations.filter { it.isType }.groupBy { it.qualifiedName }
        val ids = declarations.associateWith {
            if (byName.getValue(it.qualifiedName).size == 1) {
                canonicalIdsByQualifiedName[it.qualifiedName] ?: it.qualifiedName
            } else {
                "${it.qualifiedName}@${it.sourceFile}:${it.position}"
            }
        }
        require(ids.values.none { it.isBlank() } && ids.values.toSet().size == declarations.size) {
            "Observation node IDs must be non-blank and unique"
        }

        val nodes = declarations.map { ObservationNode(ids.getValue(it), it.kind, it.sourceFile, it.line) }
        val relationships = files.flatMap { file ->
            file.declarations.flatMap { declaration ->
                buildList {
                    val id = ids.getValue(declaration)
                    declaration.owner?.let {
                        add(ObservationRelationship(ids.getValue(it), id, "contains", declaration.sourceFile, declaration.line))
                    }
                    declaration.references.forEach { reference ->
                        val target = resolveType(reference.name, declaration, file, types) ?: return@forEach
                        add(ObservationRelationship(id, ids.getValue(target), reference.kind, declaration.sourceFile, reference.line))
                    }
                }
            }
        }
        return ObservationGraph(
            files.all { it.complete },
            nodes.sortedWith(compareBy(ObservationNode::sourceFile, ObservationNode::sourceLine, ObservationNode::id)),
            relationships.distinct().sortedWith(
                compareBy(
                    ObservationRelationship::sourceFile,
                    ObservationRelationship::sourceLine,
                    ObservationRelationship::from,
                    ObservationRelationship::to,
                    ObservationRelationship::kind,
                ),
            ),
        )
    }

    private fun normalizedPath(path: String): String {
        val normalized = path.replace('\\', '/')
        require(normalized.split('/').none { it.isEmpty() || it == "." || it == ".." } && ':' !in normalized) {
            "Observation source must have a project-relative path: $path"
        }
        return normalized
    }

    private fun parseFile(parser: TSParser, source: KotlinObservationSource): ParsedFile {
        fun parse(bytes: ByteArray): TSNode = checkNotNull(
                parser.parse(
                    ByteArray(8192), null,
                    { buffer, offset, _ ->
                        if (offset >= bytes.size) {
                            0
                        } else {
                            val size = minOf(buffer.size, bytes.size - offset)
                            bytes.copyInto(buffer, 0, offset, offset + size)
                            size
                        }
                    },
                    TSInputEncoding.TSInputEncodingUTF8,
                ),
            ) { "Tree-sitter could not parse ${source.sourceFile}" }.rootNode

        val original = source.text.encodeToByteArray()
        val root = parse(original)
        // In valid Kotlin, marker-looking text can be part of a raw string or block comment.
        if (root.hasError() || source.hasConflictMarkers) {
            val masked = maskConflictMarkers(source.text)?.encodeToByteArray()
            if (masked != null) return FileReader(source.sourceFile, masked).read(parse(masked), noConflict = false)
        }
        return FileReader(source.sourceFile, original).read(root, !source.hasConflictMarkers)
    }

    // Keep both sides and preserve original rows. Tree-sitter can then recover declarations around damaged syntax.
    private fun maskConflictMarkers(source: String): String? {
        var detected = false
        var activeWidth = 0
        val masked = source.split('\n').joinToString("\n") { line ->
            val marker = line.firstOrNull()
            if (marker == null || marker !in "<>=|") return@joinToString line
            val width = line.takeWhile { it == marker }.length
            val tail = line.drop(width)
            val labeledMarker = width >= 7 && (tail.isBlank() || tail.startsWith(' ') || tail.startsWith('\t'))
            val mask = when (marker) {
                '<' -> labeledMarker.also { if (it) activeWidth = width }
                '>' -> (labeledMarker && (width == activeWidth || tail.isNotBlank())).also { if (it) activeWidth = 0 }
                '|' -> labeledMarker && width == activeWidth
                '=' -> width >= 7 && width == activeWidth && tail.isBlank()
                else -> false
            }
            if (mask) {
                detected = true
                if (line.endsWith('\r')) "\r" else ""
            } else {
                line
            }
        }
        return masked.takeIf { detected }
    }

    private fun resolveType(
        name: String,
        declaration: Declaration,
        file: ParsedFile,
        types: Map<String, List<Declaration>>,
    ): Declaration? {
        val head = name.substringBefore('.')
        val suffix = name.removePrefix(head)
        val typeScope = if (declaration.isType) declaration else declaration.owner
        for (scope in generateSequence(typeScope) { it.owner }) {
            if (head in scope.typeParameters) return null
        }
        if (head in declaration.typeParameters) return null

        for (scope in generateSequence(typeScope) { it.owner }) {
            val scopedHead = "${scope.qualifiedName}.$head"
            if (scopedHead in types) return types[scopedHead + suffix]?.singleOrNull()
        }
        file.explicitImports[head]?.let { targets ->
            return targets.singleOrNull()?.let { types[it + suffix]?.singleOrNull() }
        }

        val packageHead = qualify(file.packageName, head)
        if (packageHead in types) return types[packageHead + suffix]?.singleOrNull()
        if (suffix.isNotEmpty()) types[name]?.let { return it.singleOrNull() }
        // Multiple wildcard imports can refer to unobserved declarations, so don't choose between them.
        return file.wildcardImports.singleOrNull()?.let { types["$it.$name"]?.singleOrNull() }
    }

    private class Declaration(
        val qualifiedName: String,
        val kind: String,
        val sourceFile: String,
        val line: Int,
        val position: Int,
        val owner: Declaration?,
        val isType: Boolean,
        val typeParameters: Set<String>,
        val references: List<TypeReference>,
    )

    private data class TypeReference(val name: String, val line: Int, val kind: String)

    private data class ParsedFile(
        val complete: Boolean,
        val packageName: String,
        val explicitImports: Map<String, Set<String>>,
        val wildcardImports: Set<String>,
        val declarations: List<Declaration>,
    )

    private class FileReader(private val file: String, private val bytes: ByteArray) {
        private val declarations = mutableListOf<Declaration>()

        fun read(root: TSNode, noConflict: Boolean): ParsedFile {
            val packageName = root.named("package_header")?.named("identifier")?.qualifiedIdentifier().orEmpty()
            val explicit = mutableMapOf<String, MutableSet<String>>()
            val wildcards = mutableSetOf<String>()
            root.namedChildren().filter { it.type == "import_list" }.flatMap { it.namedChildren() }.forEach { import ->
                if (import.type != "import_header" || import.hasError()) return@forEach
                val target = import.named("identifier")?.qualifiedIdentifier() ?: return@forEach
                if (import.named("wildcard_import") != null) {
                    wildcards += target
                } else {
                    val alias = import.named("import_alias")?.named("type_identifier")?.identifier()
                    explicit.getOrPut(alias ?: target.substringAfterLast('.')) { mutableSetOf() }.add(target)
                }
            }
            readMembers(root, packageName, null)
            return ParsedFile(noConflict && !root.hasError(), packageName, explicit, wildcards, declarations)
        }

        private fun readMembers(container: TSNode, prefix: String, owner: Declaration?) {
            for (node in container.namedChildren()) {
                when (node.type) {
                    "ERROR", "top_level_object" -> readMembers(node, prefix, owner)
                    "class_declaration", "object_declaration", "companion_object", "type_alias" -> readType(node, prefix, owner)
                    "function_declaration" -> add(
                        node.named("simple_identifier") ?: continue, "function", prefix, owner,
                        references = signatureTypes(node) + parameterTypes(node.named("function_value_parameters"), "parameter"),
                        typeParameters = typeParameters(node),
                    )
                    "property_declaration" -> {
                        val receiverAndBounds = signatureTypes(node, stopAt = setOf("=", "by", "property_delegate", "getter", "setter"))
                        val variables = node.named("multi_variable_declaration")?.namedChildren()?.filter { it.type == "variable_declaration" }
                            ?: listOfNotNull(node.named("variable_declaration"))
                        for (variable in variables) {
                            val name = variable.named("simple_identifier") ?: continue
                            add(
                                name, "property", prefix, owner,
                                references = receiverAndBounds + signatureTypes(variable),
                                typeParameters = typeParameters(node),
                            )
                        }
                    }
                    "enum_entry" -> {
                        val name = node.named("simple_identifier") ?: continue
                        val entry = add(name, "enum-entry", prefix, owner)
                        node.named("class_body")?.let { readMembers(it, entry.qualifiedName, entry) }
                    }
                }
            }
        }

        private fun readType(node: TSNode, prefix: String, owner: Declaration?) {
            val name = node.named("type_identifier")
            if (name == null && node.type != "companion_object") return
            val kind = when {
                node.type == "type_alias" -> "type-alias"
                node.type == "object_declaration" || node.type == "companion_object" -> "object"
                node.children().any { it.type == "interface" } -> "interface"
                node.children().any { it.type == "enum" } -> "enum"
                else -> "class"
            }
            val parameters = node.named("primary_constructor")?.namedChildren()?.filter { it.type == "class_parameter" }.orEmpty()
            val type = add(
                name ?: node, kind, prefix, owner, isType = true, typeParameters = typeParameters(node),
                references = signatureTypes(node, stopAt = emptySet()) +
                    parameters.filter { it.named("binding_pattern_kind") == null }.flatMap { signatureTypes(it) } +
                    node.namedChildren().filter { it.type == "delegation_specifier" }.flatMap { delegation ->
                        delegation.namedChildren().firstOrNull()?.let { specifier ->
                            when (specifier.type) {
                                "constructor_invocation", "explicit_delegation" ->
                                    specifier.namedChildren().firstOrNull()?.let { typeReferences(it, "inherits") }
                                else -> typeReferences(specifier, "inherits")
                            }
                        }.orEmpty()
                    },
                explicitName = if (name == null) "Companion" else null,
            )
            for (parameter in parameters) {
                if (parameter.named("binding_pattern_kind") == null) continue
                val property = parameter.named("simple_identifier") ?: continue
                add(property, "property", type.qualifiedName, type, references = signatureTypes(parameter))
            }
            (node.named("class_body") ?: node.named("enum_class_body"))?.let { readMembers(it, type.qualifiedName, type) }
        }

        private fun add(
            name: TSNode,
            kind: String,
            prefix: String,
            owner: Declaration?,
            isType: Boolean = false,
            typeParameters: Set<String> = emptySet(),
            references: List<TypeReference> = emptyList(),
            explicitName: String? = null,
        ): Declaration = Declaration(
            qualify(prefix, explicitName ?: name.identifier()), kind, file, name.line(), name.startByte, owner,
            isType, typeParameters, references,
        ).also(declarations::add)

        private fun typeParameters(node: TSNode): Set<String> =
            node.named("type_parameters")?.namedChildren().orEmpty().filter { it.type == "type_parameter" }
                .mapNotNull { it.named("type_identifier")?.identifier() }.toSet()

        private fun parameterTypes(container: TSNode?, kind: String): List<TypeReference> =
            container?.namedChildren().orEmpty().filter { it.type == kind }.flatMap { signatureTypes(it) }

        private fun signatureTypes(node: TSNode, stopAt: Set<String> = setOf("=", "function_body")): List<TypeReference> =
            node.children().takeWhile { it.type !in stopAt }.flatMap { typeReferences(it) }

        private fun typeReferences(node: TSNode, kind: String = "references-type"): List<TypeReference> {
            if (node.isMissing) return emptyList()
            return when (node.type) {
                "user_type" -> {
                    val names = node.namedChildren().filter { it.type == "type_identifier" && !it.isMissing }
                    val name = names.joinToString(".") { it.identifier() }
                    val root = if (name.isNotEmpty() && !node.hasError()) listOf(TypeReference(name, node.line(), kind)) else emptyList()
                    root + node.namedChildren().filter { it.type == "type_arguments" }.flatMap { typeReferences(it) }
                }
                "function_type" -> {
                    val receiver = node.named("type_identifier")?.let { listOf(TypeReference(it.identifier(), it.line(), "references-type")) }.orEmpty()
                    receiver + node.namedChildren().flatMap { typeReferences(it) }
                }
                "type_arguments", "type_projection", "type_parameters", "type_parameter", "type_constraints",
                "type_constraint", "nullable_type", "not_nullable_type", "parenthesized_type",
                "parenthesized_user_type", "function_type_parameters", "parameter" ->
                    node.namedChildren().flatMap { typeReferences(it) }
                else -> emptyList()
            }
        }

        private fun TSNode.identifier(): String = bytes.decodeToString(startByte, endByte).removeSurrounding("`")

        private fun TSNode.qualifiedIdentifier(): String? =
            namedChildren().filter { it.type == "simple_identifier" }
                .takeIf { it.isNotEmpty() && it.none(TSNode::isMissing) }
                ?.joinToString(".") { it.identifier() }
    }
}

private fun qualify(prefix: String, name: String): String = if (prefix.isEmpty()) name else "$prefix.$name"

private fun TSNode.children(): List<TSNode> = (0 until childCount).map(::getChild)

private fun TSNode.namedChildren(): List<TSNode> = (0 until namedChildCount).map(::getNamedChild)

private fun TSNode.named(kind: String): TSNode? = namedChildren().firstOrNull { it.type == kind && !it.isMissing }

private fun TSNode.line(): Int = startPoint.row + 1
