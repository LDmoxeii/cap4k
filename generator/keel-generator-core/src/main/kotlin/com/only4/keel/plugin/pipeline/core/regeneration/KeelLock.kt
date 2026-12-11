package com.only4.keel.plugin.pipeline.core.regeneration

import com.fasterxml.jackson.databind.JsonNode
import com.fasterxml.jackson.databind.ObjectMapper
import com.fasterxml.jackson.dataformat.yaml.YAMLFactory
import java.nio.file.Files
import java.nio.file.Path

data class LockOutput(
    val path: String,
    val merged: String,
)

/**
 * `keel.lock`：只记输入与产物指纹，不存内容。
 *
 * 字段固定，未知键视为损坏——lock 是再生成的判据，读错比读不到更危险。
 */
data class KeelLock(
    val generatorCoordinate: String,
    val generatorVersion: String,
    val configFile: String,
    val configDigest: String,
    val modelCommit: String,
    val modelDigest: String,
    val outputs: List<LockOutput>,
    val suppressed: List<String>,
) {
    val outputsByPath: Map<String, String>
        get() = outputs.associate { output -> output.path to output.merged }
}

class KeelLockException(message: String, cause: Throwable? = null) : RuntimeException(message, cause)

object KeelLockCodec {
    const val SCHEMA = "keel.lock/v1"
    const val DEFAULT_GENERATOR_COORDINATE = "io.github.ldmoxeii:keel-generator"

    private val mapper = ObjectMapper(YAMLFactory())
    private val lockKeys = setOf("schema", "generator", "config", "model", "outputs", "suppressed")
    private val generatorKeys = setOf("coordinate", "version")
    private val configKeys = setOf("file", "digest")
    private val modelKeys = setOf("commit", "digest")
    private val outputKeys = setOf("path", "merged")

    fun read(path: Path): KeelLock? {
        if (!Files.isRegularFile(path)) {
            return null
        }
        val root = try {
            mapper.readTree(path.toFile())
        } catch (failure: Exception) {
            throw KeelLockException("$path: 期望 合法 YAML；实际 ${failure.message}", failure)
        } ?: throw KeelLockException("$path: 期望 YAML 映射；实际 空文档")
        if (!root.isObject) {
            throw KeelLockException("$path: 期望 YAML 映射；实际 ${root.nodeType}")
        }
        rejectUnknownKeys(root, lockKeys, path, "")
        val schema = root.get("schema")?.asText()
        if (schema != SCHEMA) {
            throw KeelLockException("$path: schema: 期望 $SCHEMA；实际 ${schema ?: "缺少"}")
        }
        val generator = requireObject(root, "generator", path)
        rejectUnknownKeys(generator, generatorKeys, path, "generator")
        val config = requireObject(root, "config", path)
        rejectUnknownKeys(config, configKeys, path, "config")
        val model = requireObject(root, "model", path)
        rejectUnknownKeys(model, modelKeys, path, "model")

        val outputsNode = root.get("outputs") ?: throw KeelLockException("$path: outputs: 期望 数组；实际 缺少")
        if (!outputsNode.isArray) {
            throw KeelLockException("$path: outputs: 期望 数组；实际 ${outputsNode.nodeType}")
        }
        val outputs = outputsNode.mapIndexed { index, node ->
            if (!node.isObject) {
                throw KeelLockException("$path: outputs[$index]: 期望 映射；实际 ${node.nodeType}")
            }
            rejectUnknownKeys(node, outputKeys, path, "outputs[$index]")
            val outputPath = requireText(node, "path", path, "outputs[$index]")
            val merged = requireText(node, "merged", path, "outputs[$index]")
            LockOutput(outputPath, merged)
        }
        val suppressedNode = root.get("suppressed") ?: throw KeelLockException("$path: suppressed: 期望 数组；实际 缺少")
        if (!suppressedNode.isArray || suppressedNode.any { node -> !node.isTextual }) {
            throw KeelLockException("$path: suppressed: 期望 字符串数组；实际 $suppressedNode")
        }
        return KeelLock(
            generatorCoordinate = requireText(generator, "coordinate", path, "generator"),
            generatorVersion = requireText(generator, "version", path, "generator"),
            configFile = requireText(config, "file", path, "config"),
            configDigest = requireText(config, "digest", path, "config"),
            modelCommit = requireText(model, "commit", path, "model"),
            modelDigest = requireText(model, "digest", path, "model"),
            outputs = outputs,
            suppressed = suppressedNode.map { node -> node.asText() },
        )
    }

    fun write(path: Path, lock: KeelLock) {
        val text = buildString {
            appendLine("schema: $SCHEMA")
            appendLine("generator:")
            appendLine("  coordinate: ${lock.generatorCoordinate.yamlScalar()}")
            appendLine("  version: ${lock.generatorVersion.yamlScalar()}")
            appendLine("config:")
            appendLine("  file: ${lock.configFile.yamlScalar()}")
            appendLine("  digest: ${lock.configDigest.yamlScalar()}")
            appendLine("model:")
            appendLine("  commit: ${lock.modelCommit.yamlScalar()}")
            appendLine("  digest: ${lock.modelDigest.yamlScalar()}")
            if (lock.outputs.isEmpty()) {
                appendLine("outputs: []")
            } else {
                appendLine("outputs:")
                lock.outputs.sortedBy { output -> output.path }.forEach { output ->
                    appendLine("  - path: ${output.path.yamlScalar()}")
                    appendLine("    merged: ${output.merged.yamlScalar()}")
                }
            }
            if (lock.suppressed.isEmpty()) {
                appendLine("suppressed: []")
            } else {
                appendLine("suppressed:")
                lock.suppressed.sorted().forEach { suppressedPath ->
                    appendLine("  - ${suppressedPath.yamlScalar()}")
                }
            }
        }
        Files.createDirectories(path.toAbsolutePath().normalize().parent)
        Files.writeString(path, text)
    }

    private fun requireObject(root: JsonNode, key: String, file: Path): JsonNode {
        val node = root.get(key) ?: throw KeelLockException("$file: $key: 期望 映射；实际 缺少")
        if (!node.isObject) {
            throw KeelLockException("$file: $key: 期望 映射；实际 ${node.nodeType}")
        }
        return node
    }

    private fun requireText(root: JsonNode, key: String, file: Path, parent: String): String {
        val node = root.get(key) ?: throw KeelLockException("$file: $parent.$key: 期望 非空字符串；实际 缺少")
        if (!node.isTextual || node.asText().isBlank()) {
            throw KeelLockException("$file: $parent.$key: 期望 非空字符串；实际 $node")
        }
        return node.asText()
    }

    private fun rejectUnknownKeys(node: JsonNode, allowed: Set<String>, file: Path, parent: String) {
        node.fieldNames().forEach { name ->
            if (name !in allowed) {
                val path = if (parent.isEmpty()) name else "$parent.$name"
                throw KeelLockException("$file: $path: 期望 已知键；实际 未知键")
            }
        }
    }

    private fun String.yamlScalar(): String {
        val needsQuote = isEmpty() ||
            any { char -> char in ":#{}[],&*?|-<>=!%@`\"'" || char.isWhitespace() } ||
            this == "null" || this == "true" || this == "false"
        if (!needsQuote) {
            return this
        }
        return "\"" + replace("\\", "\\\\").replace("\"", "\\\"") + "\""
    }
}
