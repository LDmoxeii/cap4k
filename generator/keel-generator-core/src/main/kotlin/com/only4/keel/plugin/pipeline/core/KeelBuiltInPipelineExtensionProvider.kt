package com.only4.keel.plugin.pipeline.core

import com.only4.keel.plugin.pipeline.api.PIPELINE_EXTENSION_SPI_VERSION
import com.only4.keel.plugin.pipeline.api.PipelineContribution
import com.only4.keel.plugin.pipeline.api.PipelineExtensionDescriptor
import com.only4.keel.plugin.pipeline.api.PipelineExtensionProvider
import com.only4.keel.plugin.pipeline.core.addon.validation.OnlyEngineValidatorAddonProvider

internal class KeelBuiltInPipelineExtensionProvider(
    configuredContributionIds: Set<String>,
) : PipelineExtensionProvider {
    override val descriptor = PipelineExtensionDescriptor(
        id = ID,
        spiVersion = PIPELINE_EXTENSION_SPI_VERSION,
        displayName = "Keel built-in addons",
    )

    override val contributions: List<PipelineContribution> =
        if (OnlyEngineValidatorAddonProvider.ID in configuredContributionIds) {
            listOf(OnlyEngineValidatorAddonProvider())
        } else {
            emptyList()
        }

    companion object {
        const val ID = "keel"
    }
}
