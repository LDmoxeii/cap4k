package com.only4.keel.plugin.pipeline.source.model

import com.only4.keel.model.loader.KeelModel
import com.only4.keel.plugin.pipeline.api.EnumManifestSnapshot
import com.only4.keel.plugin.pipeline.api.PipelineCapabilityDescriptor
import com.only4.keel.plugin.pipeline.api.PipelineCapabilityKind
import com.only4.keel.plugin.pipeline.api.ProjectConfig
import com.only4.keel.plugin.pipeline.api.SourceProvider
import com.only4.keel.plugin.pipeline.api.SourceSnapshot

/** 模型里的 `types.kind: enum` 作为共享枚举声明。 */
class ModelEnumSourceProvider(
    private val model: KeelModel,
) : SourceProvider {
    override val id: String = "model-enum"

    override val descriptor: PipelineCapabilityDescriptor =
        PipelineCapabilityDescriptor.identityOnly(id, PipelineCapabilityKind.SOURCE)

    override fun collect(config: ProjectConfig): SourceSnapshot =
        EnumManifestSnapshot(id = "model", declarations = ModelTypeProjection.enums(model))
}
