package com.only4.keel.plugin.pipeline.renderer.api

import com.only4.keel.plugin.pipeline.api.ArtifactPlanItem
import com.only4.keel.plugin.pipeline.api.ProjectConfig
import com.only4.keel.plugin.pipeline.api.RenderedArtifact

interface ArtifactRenderer {
    fun render(planItems: List<ArtifactPlanItem>, config: ProjectConfig): List<RenderedArtifact>
}
