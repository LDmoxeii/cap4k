package com.only4.keel.plugin.pipeline.core

import com.only4.keel.plugin.pipeline.api.ArtifactLayoutResolver
import com.only4.keel.plugin.pipeline.api.ArtifactOutputKind
import com.only4.keel.plugin.pipeline.api.ArtifactPlanItem
import com.only4.keel.plugin.pipeline.api.ProjectConfig
import com.only4.keel.plugin.pipeline.api.SourceConfig
import java.nio.file.Path

/**
 * 生成产物落点助手。CLI 与 Gradle 使用同一套相对路径规则，
 * 但不依赖 Gradle `Project`，只依赖项目根目录。
 */
object GeneratedSourcePaths {
    val generatedOutputKinds = setOf(ArtifactOutputKind.GENERATED_SOURCE, ArtifactOutputKind.GENERATED_RESOURCE)

    fun generatedKotlinSourceRoot(config: ProjectConfig, moduleRole: String): String? {
        val moduleRoot = config.moduleRootOrNull(moduleRole) ?: return null
        return ArtifactLayoutResolver(config.basePackage, config.artifactLayout)
            .generatedKotlinSourceRoot(moduleRoot)
    }

    fun generatedResourceRoot(config: ProjectConfig, moduleRole: String): String? {
        val moduleRoot = config.moduleRootOrNull(moduleRole) ?: return null
        return ArtifactLayoutResolver(config.basePackage, config.artifactLayout)
            .generatedResourceRoot(moduleRoot)
    }

    fun generatedKotlinSourceDirectory(rootDir: Path, config: ProjectConfig, moduleRole: String): Path? =
        generatedKotlinSourceRoot(config, moduleRole)?.let { root -> rootDir.resolve(root).toAbsolutePath().normalize() }

    fun generatedResourceDirectory(rootDir: Path, config: ProjectConfig, moduleRole: String): Path? =
        generatedResourceRoot(config, moduleRole)?.let { root -> rootDir.resolve(root).toAbsolutePath().normalize() }

    fun rebaseGeneratedSourcePlanItem(
        rootDir: Path,
        config: ProjectConfig,
        item: ArtifactPlanItem,
    ): ArtifactPlanItem {
        if (item.outputKind !in generatedOutputKinds) {
            return item
        }
        val resolvedRoot = when (item.outputKind) {
            ArtifactOutputKind.GENERATED_SOURCE -> generatedKotlinSourceRoot(config, item.moduleRole)
            ArtifactOutputKind.GENERATED_RESOURCE -> generatedResourceRoot(config, item.moduleRole)
            else -> null
        } ?: return item
        return item.copy(resolvedOutputRoot = resolvedRoot)
    }

    /**
     * `types.enumManifests` / `types.valueObjectManifests` 是清单文件的项目级声明，
     * Provider 仍只认 `sources.<id>.files`，这里把两者接上。
     */
    fun withTypeManifestSourceConfigs(config: ProjectConfig, projectDir: Path): ProjectConfig {
        var sources = config.sources
        if (config.typeRegistry.enumManifestFiles.isNotEmpty()) {
            sources = sources + ("enum-manifest" to manifestSource(config.typeRegistry.enumManifestFiles, projectDir))
        }
        if (config.typeRegistry.valueObjectManifestFiles.isNotEmpty()) {
            sources = sources + (
                "value-object-manifest" to manifestSource(config.typeRegistry.valueObjectManifestFiles, projectDir)
                )
        }
        return if (sources === config.sources) config else config.copy(sources = sources)
    }

    private fun manifestSource(files: List<String>, projectDir: Path): SourceConfig =
        SourceConfig(
            options = mapOf(
                "files" to files.map { path ->
                    projectDir.resolve(path).toAbsolutePath().normalize().toString()
                },
            ),
        )

    /**
     * 把 source options 里的项目相对路径按 `projectDir` 解析成绝对路径，并补齐 Provider
     * 需要的 `projectDir`。选项语义仍归各 Provider 所有；这里只消除对进程工作目录的依赖，
     * 让 CLI 与 Gradle 得到完全相同的 Path 输入。
     */
    fun resolveSourceOptions(config: ProjectConfig, projectDir: Path): ProjectConfig {
        if (config.sources.isEmpty()) {
            return config
        }
        var changed = false
        val resolved = config.sources.mapValues { (sourceId, source) ->
            val options = when (sourceId) {
                "design-json" -> resolveDesignJsonOptions(source.options, projectDir)
                "enum-manifest", "value-object-manifest" ->
                    resolveAbsolutePathList(source.options, "files", projectDir)

                "ir-analysis" -> resolveAbsolutePathList(source.options, "inputDirs", projectDir) +
                    ("projectDir" to projectDir.toString())

                else -> source.options
            }
            if (options != source.options) {
                changed = true
            }
            source.copy(options = options)
        }
        return if (changed) config.copy(sources = resolved) else config
    }

    private fun resolveDesignJsonOptions(
        options: Map<String, Any?>,
        projectDir: Path,
    ): Map<String, Any?> {
        val manifestFile = options["manifestFile"]?.toString()?.takeIf(String::isNotBlank)
        if (manifestFile != null) {
            val configuredProjectDir = options["projectDir"]?.toString()?.takeIf(String::isNotBlank)
            val manifestProjectDir = configuredProjectDir?.let { value ->
                val path = Path.of(value)
                if (path.isAbsolute) path else projectDir.resolve(path)
            } ?: projectDir
            val normalizedProjectDir = manifestProjectDir.toAbsolutePath().normalize()
            return options + mapOf(
                "manifestFile" to resolveProjectPath(normalizedProjectDir, manifestFile),
                "projectDir" to normalizedProjectDir.toString(),
            )
        }
        return resolveAbsolutePathList(options, "files", projectDir)
    }

    private fun resolveAbsolutePathList(
        options: Map<String, Any?>,
        key: String,
        projectDir: Path,
    ): Map<String, Any?> {
        val values = options[key] as? List<*> ?: return options
        if (values.isEmpty()) {
            return options
        }
        val resolved = values.map { value -> resolveProjectPath(projectDir, value.toString()) }
        return options + (key to resolved)
    }

    private fun resolveProjectPath(projectDir: Path, value: String): String {
        val path = Path.of(value)
        return if (path.isAbsolute) {
            path.normalize().toString()
        } else {
            projectDir.resolve(path).toAbsolutePath().normalize().toString()
        }
    }
}
