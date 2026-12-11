package com.only4.keel.plugin.pipeline.source.model

import com.only4.keel.model.loader.KeelModel
import com.only4.keel.plugin.pipeline.api.PipelineCapabilityDescriptor
import com.only4.keel.plugin.pipeline.api.PipelineCapabilityKind
import com.only4.keel.plugin.pipeline.api.ProjectConfig
import com.only4.keel.plugin.pipeline.api.SourceProvider
import com.only4.keel.plugin.pipeline.api.SourceSnapshot

/**
 * 模型里的聚合作为表快照输入。id 与 `keel.yaml` 的 `sources:` 键一致：`model`。
 */
class ModelSchemaSourceProvider(
    private val model: KeelModel,
) : SourceProvider {
    override val id: String = "model"

    override val descriptor: PipelineCapabilityDescriptor =
        PipelineCapabilityDescriptor.identityOnly(id, PipelineCapabilityKind.SOURCE)

    override fun collect(config: ProjectConfig): SourceSnapshot =
        ModelSchemaProjection.project(model)
}
