package com.only4.keel.plugin.pipeline.gradle

import java.nio.file.Path
import kotlin.io.path.createDirectories
import kotlin.io.path.writeText

/**
 * 测试用的最小 `keel.yaml` 生成器。配置只允许来自 keel.yaml，测试不再经过已删除的 DSL。
 */
internal class KeelYamlBuilder {
    private var basePackage: String? = null
    private var layout: String = "multi-module"
    private val modules = linkedMapOf<String, String>()
    private val enumManifests = mutableListOf<String>()
    private val valueObjectManifests = mutableListOf<String>()
    private var registryFile: String? = null
    private val sources = linkedMapOf<String, Map<String, Any?>>()
    private val generators = linkedMapOf<String, Map<String, Any?>>()
    private var preset: String? = null
    private val overrideDirs = mutableListOf<String>()
    private var conflictPolicy: String? = null
    private val templateConflictPolicies = linkedMapOf<String, String>()
    private val artifactLayout = linkedMapOf<String, String>()
    private var identifierDefaultPolicy: String? = null
    private val columnPolicyDefaults = linkedMapOf<String, String>()
    private var modelBlock: String? = null

    fun project(basePackage: String, layout: String = "multi-module") = apply {
        this.basePackage = basePackage
        this.layout = layout
    }

    fun modules(vararg entries: Pair<String, String>) = apply {
        modules.putAll(entries)
    }

    fun singleModule() = apply {
        layout = "single-module"
        modules.clear()
    }

    fun model(dir: String = "model", includes: List<String> = listOf("*.model.yaml")) = apply {
        modelBlock = "model:\n" + "  dir: ${quote(dir)}\n" +
            "  include: ${inlineList(includes)}\n"
    }

    fun source(id: String, options: Map<String, Any?> = emptyMap()) = apply {
        sources[id] = options
    }

    fun generator(id: String, options: Map<String, Any?> = emptyMap()) = apply {
        generators[id] = options
    }

    fun enumManifests(vararg files: String) = apply {
        enumManifests += files
    }

    fun valueObjectManifests(vararg files: String) = apply {
        valueObjectManifests += files
    }

    fun registryFile(path: String) = apply {
        registryFile = path
    }

    fun templates(
        preset: String? = null,
        overrideDirs: List<String> = emptyList(),
        conflictPolicy: String? = null,
        templateConflictPolicies: Map<String, String> = emptyMap(),
    ) = apply {
        this.preset = preset
        this.overrideDirs += overrideDirs
        this.conflictPolicy = conflictPolicy
        this.templateConflictPolicies.putAll(templateConflictPolicies)
    }

    fun packageLayout(name: String, packageRoot: String, packageSuffix: String = "", defaultPackage: String = "") = apply {
        artifactLayout[name] = "  $name:\n" +
            "    packageRoot: ${quote(packageRoot)}\n" +
            "    packageSuffix: ${quote(packageSuffix)}\n" +
            "    defaultPackage: ${quote(defaultPackage)}\n"
    }

    fun outputRoot(name: String, outputRoot: String) = apply {
        artifactLayout[name] = "  $name:\n    outputRoot: ${quote(outputRoot)}\n"
    }

    fun artifactRule(name: String, id: String) = apply {
        artifactLayout[name] = "  $name:\n    id: ${quote(id)}\n"
    }

    fun managedFields(
        identifierDefaultPolicy: String? = null,
        columnPolicyDefaults: Map<String, String> = emptyMap(),
    ) = apply {
        this.identifierDefaultPolicy = identifierDefaultPolicy
        this.columnPolicyDefaults.putAll(columnPolicyDefaults)
    }

    fun build(): String = buildString {
        val project = requireNotNull(basePackage) { "project.basePackage is required" }
        appendLine("project:")
        appendLine("  basePackage: ${quote(project)}")
        appendLine("  layout: $layout")
        if (modules.isNotEmpty()) {
            appendLine("modules:")
            modules.forEach { (role, path) -> appendLine("  $role: ${quote(path)}") }
        }
        modelBlock?.let(::append)
        if (enumManifests.isNotEmpty() || valueObjectManifests.isNotEmpty() || registryFile != null) {
            appendLine("types:")
            registryFile?.let { appendLine("  registryFile: ${quote(it)}") }
            if (enumManifests.isNotEmpty()) {
                appendLine("  enumManifests: ${inlineList(enumManifests)}")
            }
            if (valueObjectManifests.isNotEmpty()) {
                appendLine("  valueObjectManifests: ${inlineList(valueObjectManifests)}")
            }
        }
        if (sources.isNotEmpty()) {
            appendLine("sources:")
            sources.forEach { (id, options) ->
                appendLine("  $id:")
                appendOptions(options)
            }
        }
        if (generators.isNotEmpty()) {
            appendLine("generators:")
            generators.forEach { (id, options) ->
                if (options.isEmpty()) {
                    appendLine("  $id: {}")
                } else {
                    appendLine("  $id:")
                    appendOptions(options)
                }
            }
        }
        if (preset != null || overrideDirs.isNotEmpty() || conflictPolicy != null || templateConflictPolicies.isNotEmpty()) {
            appendLine("templates:")
            preset?.let { appendLine("  preset: ${quote(it)}") }
            if (overrideDirs.isNotEmpty()) {
                appendLine("  overrideDirs: ${inlineList(overrideDirs)}")
            }
            conflictPolicy?.let { appendLine("  conflictPolicy: ${quote(it)}") }
            if (templateConflictPolicies.isNotEmpty()) {
                appendLine("  templateConflictPolicies:")
                templateConflictPolicies.forEach { (id, policy) -> appendLine("    $id: ${quote(policy)}") }
            }
        }
        if (artifactLayout.isNotEmpty()) {
            appendLine("artifactLayout:")
            artifactLayout.values.forEach(::append)
        }
        if (identifierDefaultPolicy != null || columnPolicyDefaults.isNotEmpty()) {
            appendLine("managedFields:")
            identifierDefaultPolicy?.let { appendLine("  identifierDefaultPolicy: ${quote(it)}") }
            if (columnPolicyDefaults.isNotEmpty()) {
                appendLine("  columnPolicyDefaults:")
                columnPolicyDefaults.forEach { (column, policy) -> appendLine("    ${quoteKey(column)}: ${quote(policy)}") }
            }
        }
    }

    private fun StringBuilder.appendOptions(options: Map<String, Any?>) {
        if (options.isEmpty()) {
            appendLine("    options: {}")
            return
        }
        appendLine("    options:")
        options.forEach { (key, value) -> appendLine("      ${quoteKey(key)}: ${renderValue(value)}") }
    }
}

internal fun writeKeelYaml(projectDir: Path, yaml: String): Path {
    projectDir.createDirectories()
    val file = projectDir.resolve("keel.yaml")
    file.writeText(yaml.trimEnd() + "\n")
    return file
}

internal fun writeKeelYaml(projectDir: Path, configure: KeelYamlBuilder.() -> Unit): Path =
    writeKeelYaml(projectDir, KeelYamlBuilder().apply(configure).build())

private fun renderValue(value: Any?): String = when (value) {
    null -> "null"
    is Boolean, is Number -> value.toString()
    is List<*> -> inlineList(value.map { it.toString() })
    is Map<*, *> -> value.entries.joinToString(", ", "[", "]") { (k, v) ->
        "${quote(k.toString())}: ${renderValue(v)}"
    }

    else -> quote(value.toString())
}

private fun inlineList(values: List<String>): String =
    values.joinToString(", ", "[", "]") { quote(it) }

private fun quote(value: String): String =
    "\"" + value.replace("\\", "\\\\").replace("\"", "\\\"") + "\""

private fun quoteKey(value: String): String =
    if (value.matches(Regex("[A-Za-z0-9_.-]+"))) value else quote(value)
