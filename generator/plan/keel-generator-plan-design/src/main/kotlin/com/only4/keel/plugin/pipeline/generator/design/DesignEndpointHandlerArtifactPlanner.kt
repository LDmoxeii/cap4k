package com.only4.keel.plugin.pipeline.generator.design

import com.only4.keel.plugin.pipeline.api.ArtifactLayoutResolver
import com.only4.keel.plugin.pipeline.api.ArtifactPlanItem
import com.only4.keel.plugin.pipeline.api.CanonicalModel
import com.only4.keel.plugin.pipeline.api.GeneratorProvider
import com.only4.keel.plugin.pipeline.api.PipelineCapabilityDescriptor
import com.only4.keel.plugin.pipeline.api.ProjectConfig

/**
 * 入口骨架：只产出 `EndpointHandler<Request, Response>` 的空实现。
 *
 * 不绑定 Command / Query：一个入口可以先查多次再发命令，调用关系属于 handler 体，不属于模型。
 */
class DesignEndpointHandlerArtifactPlanner : GeneratorProvider {
    override val id: String = "endpoint-handler"
    override val descriptor: PipelineCapabilityDescriptor = designDescriptor(
        providerId = id,
        displayName = "Endpoint Handler Skeleton Generator",
        tacticalCarrier = "EndpointHandler",
        boundaries = runtimeDesignBoundaries(),
    )

    override fun plan(config: ProjectConfig, model: CanonicalModel): List<ArtifactPlanItem> {
        val blocks = model.designBlocks.filter { block -> block.selects(id) }
        if (blocks.isEmpty()) {
            return emptyList()
        }

        val adapterRoot = requireRelativeModuleRoot(config, "adapter")
        val artifactLayout = ArtifactLayoutResolver(config.basePackage, config.artifactLayout)

        return blocks.map { block ->
            val endpoint = requireNotNull(block.request) {
                "endpoint ${block.name} is missing its canonical request"
            }
            val endpointType = "${endpoint.identity.packageName}.${endpoint.identity.typePath.first()}"
            val packageName = artifactLayout.designEndpointHandlerPackage(block.packageName)
            val typeName = "${block.name}Handler"

            ArtifactPlanItem(
                generatorId = id,
                moduleRole = "adapter",
                templateId = "design/endpoint_handler.kt.peb",
                outputPath = artifactLayout.kotlinSourcePath(adapterRoot, packageName, typeName),
                context = mapOf(
                    "packageName" to packageName,
                    "typeName" to typeName,
                    "endpointType" to endpointType,
                    "descriptionCommentText" to block.description.toKDocCommentText(),
                ),
                origin = block.artifactOrigin(),
                conflictPolicy = config.templates.conflictPolicy,
            )
        }
    }
}
