package com.only4.keel.plugin.pipeline.source.model

import com.only4.keel.model.loader.KeelModel
import com.only4.keel.plugin.pipeline.api.PipelineCapabilityDescriptor
import com.only4.keel.plugin.pipeline.api.PipelineCapabilityKind
import com.only4.keel.plugin.pipeline.api.ProjectConfig
import com.only4.keel.plugin.pipeline.api.SourceProvider
import com.only4.keel.plugin.pipeline.api.SourceSnapshot
import com.only4.keel.plugin.pipeline.api.ValueObjectManifestSnapshot

/** 模型里的 `types.kind: value-object` 作为值对象声明。 */
class ModelValueObjectSourceProvider(
    private val model: KeelModel,
) : SourceProvider {
    override val id: String = "model-value-object"

    override val descriptor: PipelineCapabilityDescriptor =
        PipelineCapabilityDescriptor.identityOnly(id, PipelineCapabilityKind.SOURCE)

    override fun collect(config: ProjectConfig): SourceSnapshot =
        ValueObjectManifestSnapshot(
            id = "model",
            declarations = ModelTypeProjection.valueObjects(model, config),
        )
}
