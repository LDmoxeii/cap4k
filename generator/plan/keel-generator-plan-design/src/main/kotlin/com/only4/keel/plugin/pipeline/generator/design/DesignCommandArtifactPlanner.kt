package com.only4.keel.plugin.pipeline.generator.design

import com.only4.keel.plugin.pipeline.api.*

class DesignCommandArtifactPlanner : GeneratorProvider {
    override val id: String = "command"
    override val descriptor: PipelineCapabilityDescriptor = designDescriptor(
        providerId = id,
        displayName = "Command Generator",
        tacticalCarrier = "Command",
        boundaries = runtimeDesignBoundaries(),
    )

    override fun plan(config: ProjectConfig, model: CanonicalModel): List<ArtifactPlanItem> {
        val blocks = model.designBlocks.filter { block -> block.selects(id) }
        if (blocks.isEmpty()) {
            return emptyList()
        }

        val applicationRoot = requireRelativeModuleRoot(config, "application")
        val artifactLayout = ArtifactLayoutResolver(config.basePackage, config.artifactLayout)

        return blocks.map { block ->
            val typeName = block.commandTypeName()
            val packageName = artifactLayout.designCommandPackage(block.packageName)

            ArtifactPlanItem(
                generatorId = id,
                moduleRole = "application",
                templateId = "design/command.kt.peb",
                outputPath = artifactLayout.kotlinSourcePath(applicationRoot, packageName, typeName),
                context = DesignPayloadRenderModelFactory.createForCommandBlock(
                    packageName = packageName,
                    block = block,
                ).toContextMap() + mapOf("buildingBlock" to block.buildingBlockContext(id)),
                origin = block.artifactOrigin(),
                conflictPolicy = config.templates.conflictPolicy,
                // 命令模板在同一文件里产出 Request/Response 与 Handler 方法体：
                // 它不是纯投影，必须走三方合并保护手写实现。
                ownership = ArtifactOwnership.SHARED,
            )
        }
    }
}
