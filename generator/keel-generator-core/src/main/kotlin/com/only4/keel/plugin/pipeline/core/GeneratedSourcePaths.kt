package com.only4.keel.plugin.pipeline.core

import com.only4.keel.plugin.pipeline.api.ArtifactLayoutResolver
import com.only4.keel.plugin.pipeline.api.ArtifactOutputKind
import com.only4.keel.plugin.pipeline.api.ArtifactPlanItem
import com.only4.keel.plugin.pipeline.api.ProjectConfig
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

}
