package com.only4.keel.plugin.pipeline.core

import com.only4.keel.plugin.pipeline.api.RenderedArtifact

interface ArtifactExporter {
    fun export(artifacts: List<RenderedArtifact>): List<String>
}

class NoopArtifactExporter : ArtifactExporter {
    override fun export(artifacts: List<RenderedArtifact>): List<String> = emptyList()
}
