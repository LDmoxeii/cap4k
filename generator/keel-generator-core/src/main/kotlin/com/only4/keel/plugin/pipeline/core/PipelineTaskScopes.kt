package com.only4.keel.plugin.pipeline.core

import com.only4.keel.plugin.pipeline.api.GeneratorProvider
import com.only4.keel.plugin.pipeline.api.ProjectConfig
import com.only4.keel.plugin.pipeline.api.SourceProvider

/**
 * 公开任务各自能看到的能力切面。CLI 与 Gradle 任务共用这里的裁剪规则，
 * 保证同一项目在两个入口渲染出同一批产物。
 */
object PipelineTaskScopes {
    private val sourceTaskGeneratorIds = setOf(
        "command",
        "query",
        "query-handler",
        "capability",
        "capability-handler",
        "endpoint",
        "domain-event",
        "domain-subscriber",
        "domain-service",
        "integration-event",
        "integration-subscriber",
        "types-value-object",
        "aggregate",
        "aggregate-projection",
    )
    private val generatedSourceTaskGeneratorIds =
        setOf("types-value-object", "aggregate", "aggregate-projection", "endpoint-rpc")

    fun sourceTaskConfig(config: ProjectConfig): ProjectConfig =
        config.copy(
            generators = config.generators.filterKeys { it in sourceTaskGeneratorIds },
        )

    fun generatedSourceTaskConfig(config: ProjectConfig): ProjectConfig =
        config.copy(
            generators = config.generators.filterKeys { it in generatedSourceTaskGeneratorIds },
        )

    fun analysisTaskConfig(config: ProjectConfig): ProjectConfig {
        val generatorIds = KeelPipeline.analysisGeneratorProviders().mapTo(linkedSetOf(), GeneratorProvider::id)
        return config.copy(
            generators = config.generators.filterKeys(generatorIds::contains),
        )
    }
}
