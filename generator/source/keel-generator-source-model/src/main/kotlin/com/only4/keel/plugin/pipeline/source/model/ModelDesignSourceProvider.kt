package com.only4.keel.plugin.pipeline.source.model

import com.only4.keel.model.loader.KeelModel
import com.only4.keel.plugin.pipeline.api.PipelineCapabilityDescriptor
import com.only4.keel.plugin.pipeline.api.PipelineCapabilityKind
import com.only4.keel.plugin.pipeline.api.ProjectConfig
import com.only4.keel.plugin.pipeline.api.SourceProvider
import com.only4.keel.plugin.pipeline.api.SourceSnapshot

/** 模型里的操作、入口与事件作为设计快照输入。 */
class ModelDesignSourceProvider(
    private val model: KeelModel,
) : SourceProvider {
    override val id: String = "model-design"

    override val descriptor: PipelineCapabilityDescriptor =
        PipelineCapabilityDescriptor.identityOnly(id, PipelineCapabilityKind.SOURCE)

    override fun collect(config: ProjectConfig): SourceSnapshot =
        ModelDesignProjection.project(model)
}
