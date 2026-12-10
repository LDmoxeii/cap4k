package com.only4.keel.plugin.pipeline.generator.design.types

internal data class ImportResolutionResult(
    val renderedType: String,
    val imports: Set<String>,
    val qualifiedFallback: Boolean,
)
