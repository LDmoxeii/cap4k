package com.only4.keel.plugin.pipeline.core

import com.only4.keel.plugin.pipeline.api.ArtifactPlanItem
import com.only4.keel.plugin.pipeline.api.GeneratorProvider
import com.only4.keel.plugin.pipeline.api.PipelineCapabilityDescriptor
import com.only4.keel.plugin.pipeline.api.PipelineResult
import com.only4.keel.plugin.pipeline.api.PipelineRunner
import com.only4.keel.plugin.pipeline.api.ProjectConfig
import com.only4.keel.plugin.pipeline.api.SourceProvider
import com.only4.keel.plugin.pipeline.generator.aggregate.AggregateArtifactPlanner
import com.only4.keel.plugin.pipeline.generator.aggregate.AggregateProjectionArtifactPlanner
import com.only4.keel.plugin.pipeline.generator.aggregate.EnumManifestArtifactPlanner
import com.only4.keel.plugin.pipeline.generator.design.DesignCapabilityArtifactPlanner
import com.only4.keel.plugin.pipeline.generator.design.DesignCapabilityHandlerArtifactPlanner
import com.only4.keel.plugin.pipeline.generator.design.DesignCommandArtifactPlanner
import com.only4.keel.plugin.pipeline.generator.design.DesignDomainEventArtifactPlanner
import com.only4.keel.plugin.pipeline.generator.design.DesignDomainEventHandlerArtifactPlanner
import com.only4.keel.plugin.pipeline.generator.design.DesignDomainServiceArtifactPlanner
import com.only4.keel.plugin.pipeline.generator.design.DesignEndpointArtifactPlanner
import com.only4.keel.plugin.pipeline.generator.design.DesignEndpointHandlerArtifactPlanner
import com.only4.keel.plugin.pipeline.generator.design.DesignEndpointRpcArtifactPlanner
import com.only4.keel.plugin.pipeline.generator.design.DesignIntegrationEventArtifactPlanner
import com.only4.keel.plugin.pipeline.generator.design.DesignIntegrationEventSubscriberArtifactPlanner
import com.only4.keel.plugin.pipeline.generator.design.DesignQueryArtifactPlanner
import com.only4.keel.plugin.pipeline.generator.design.DesignQueryHandlerArtifactPlanner
import com.only4.keel.plugin.pipeline.generator.flow.FlowArtifactPlanner
import com.only4.keel.plugin.pipeline.generator.types.ValueObjectArtifactPlanner
import com.only4.keel.plugin.pipeline.renderer.pebble.PebbleArtifactRenderer
import com.only4.keel.plugin.pipeline.renderer.pebble.PresetTemplateResolver
import com.only4.keel.plugin.pipeline.source.db.DbSchemaSourceProvider
import com.only4.keel.plugin.pipeline.source.designjson.DesignJsonSourceProvider
import com.only4.keel.plugin.pipeline.source.enummanifest.EnumManifestSourceProvider
import com.only4.keel.plugin.pipeline.source.ir.IrAnalysisSourceProvider
import com.only4.keel.plugin.pipeline.source.valueobject.ValueObjectManifestSourceProvider
import java.io.File
import java.nio.file.Path

/**
 * 内置能力目录。CLI 与 Gradle 插件共用这一份清单，不各自维护 Provider 列表。
 */
object KeelPipeline {
    fun authoringSourceProviders(): List<SourceProvider> = listOf(
        DbSchemaSourceProvider(),
        EnumManifestSourceProvider(),
        ValueObjectManifestSourceProvider(),
        DesignJsonSourceProvider(),
    )

    fun analysisSourceProviders(): List<SourceProvider> = listOf(
        IrAnalysisSourceProvider(),
    )

    fun authoringGeneratorProviders(): List<GeneratorProvider> = listOf(
        DesignCommandArtifactPlanner(),
        DesignQueryArtifactPlanner(),
        DesignQueryHandlerArtifactPlanner(),
        DesignCapabilityArtifactPlanner(),
        DesignCapabilityHandlerArtifactPlanner(),
        DesignEndpointArtifactPlanner(),
        DesignEndpointHandlerArtifactPlanner(),
        DesignEndpointRpcArtifactPlanner(),
        DesignDomainEventArtifactPlanner(),
        DesignDomainEventHandlerArtifactPlanner(),
        DesignDomainServiceArtifactPlanner(),
        DesignIntegrationEventArtifactPlanner(),
        DesignIntegrationEventSubscriberArtifactPlanner(),
        ValueObjectArtifactPlanner(),
        EnumManifestArtifactPlanner(),
        AggregateArtifactPlanner(),
        AggregateProjectionArtifactPlanner(),
    )

    fun analysisGeneratorProviders(): List<GeneratorProvider> = listOf(
        FlowArtifactPlanner(),
    )

    fun capabilityDescriptors(): List<PipelineCapabilityDescriptor> =
        (authoringSourceProviders() + analysisSourceProviders()).map(SourceProvider::descriptor) +
            (authoringGeneratorProviders() + analysisGeneratorProviders()).map(GeneratorProvider::descriptor)
}

/**
 * 唯一的 `DefaultPipelineRunner` 组装点。Gradle 任务与 CLI 都经过这里；
 * 差异只有输出根、扩展 jar 来源和可选的产物路径改写。
 */
object KeelRunnerAssembly {
    fun build(
        projectDir: Path,
        config: ProjectConfig,
        extensionFiles: Collection<File>,
        exportEnabled: Boolean,
        generatedSourcesOnly: Boolean,
        analysis: Boolean,
        outDir: Path = projectDir,
        transformPlanItem: ((ArtifactPlanItem) -> ArtifactPlanItem)? = null,
    ): PipelineRunner {
        val resolvedConfig = GeneratedSourcePaths.resolveSourceOptions(config, projectDir)
        val runtime = loadPipelineExtensionRuntime(
            files = extensionFiles,
            parent = KeelRunnerAssembly::class.java.classLoader,
            config = resolvedConfig,
        )
        val renderer = PebbleArtifactRenderer(
            PresetTemplateResolver(
                preset = resolvedConfig.templates.preset,
                overrideDirs = resolvedConfig.templates.overrideDirs,
                addonTemplateClassLoaders = runtime.addonTemplateClassLoaders,
            )
        )
        val exporter = if (exportEnabled) {
            val filesystemExporter = FilesystemArtifactExporter(outDir)
            if (generatedSourcesOnly) {
                FilteringArtifactExporter(filesystemExporter) { artifact ->
                    artifact.outputKind in GeneratedSourcePaths.generatedOutputKinds
                }
            } else {
                filesystemExporter
            }
        } else {
            NoopArtifactExporter()
        }
        val transform = transformPlanItem ?: { item ->
            GeneratedSourcePaths.rebaseGeneratedSourcePlanItem(projectDir, resolvedConfig, item)
        }
        val runner: PipelineRunner = DefaultPipelineRunner(
            sources = if (analysis) KeelPipeline.analysisSourceProviders() else KeelPipeline.authoringSourceProviders(),
            generators = if (analysis) {
                KeelPipeline.analysisGeneratorProviders()
            } else {
                KeelPipeline.authoringGeneratorProviders()
            },
            assembler = DefaultCanonicalAssembler(),
            renderer = renderer,
            exporter = exporter,
            transformPlanItem = transform,
            includePlanItem = if (generatedSourcesOnly) {
                { item -> item.outputKind in GeneratedSourcePaths.generatedOutputKinds }
            } else {
                { true }
            },
            artifactAddons = runtime.artifactAddons,
            managedFieldPolicies = runtime.managedFieldPolicies,
        ).closeAfterRun(runtime)
        return ConfigOverrideRunner(
            projectDir = projectDir,
            resolvedConfig = resolvedConfig,
            delegate = runner,
            injectTypeManifestSources = !analysis,
        )
    }
}

/**
 * 共享渲染门面：`keel render` 与 Gradle `keel*` 任务只在这里进入流水线。
 */
class KeelRenderer(private val projectDir: Path) {

    fun render(
        config: ProjectConfig,
        extensionJars: List<Path> = emptyList(),
        outDir: Path = projectDir,
    ): PipelineResult = runPipeline(
        config = PipelineTaskScopes.sourceTaskConfig(config),
        extensionJars = extensionJars,
        outDir = outDir,
        exportEnabled = true,
        generatedSourcesOnly = false,
        analysis = false,
    )

    fun plan(
        config: ProjectConfig,
        extensionJars: List<Path> = emptyList(),
    ): PipelineResult = runPipeline(
        config = PipelineTaskScopes.sourceTaskConfig(config),
        extensionJars = extensionJars,
        outDir = projectDir,
        exportEnabled = false,
        generatedSourcesOnly = false,
        analysis = false,
    )

    fun renderGeneratedSources(
        config: ProjectConfig,
        extensionJars: List<Path> = emptyList(),
        outDir: Path = projectDir,
    ): PipelineResult = runPipeline(
        config = PipelineTaskScopes.generatedSourceTaskConfig(config),
        extensionJars = extensionJars,
        outDir = outDir,
        exportEnabled = true,
        generatedSourcesOnly = true,
        analysis = false,
    )

    fun planAnalysis(
        config: ProjectConfig,
        extensionJars: List<Path> = emptyList(),
    ): PipelineResult = runPipeline(
        config = PipelineTaskScopes.analysisTaskConfig(config),
        extensionJars = extensionJars,
        outDir = projectDir,
        exportEnabled = false,
        generatedSourcesOnly = false,
        analysis = true,
    )

    fun generateAnalysis(
        config: ProjectConfig,
        extensionJars: List<Path> = emptyList(),
        outDir: Path = projectDir,
    ): PipelineResult = runPipeline(
        config = PipelineTaskScopes.analysisTaskConfig(config),
        extensionJars = extensionJars,
        outDir = outDir,
        exportEnabled = true,
        generatedSourcesOnly = false,
        analysis = true,
    )

    fun descriptors(): List<PipelineCapabilityDescriptor> = KeelPipeline.capabilityDescriptors()

    private fun runPipeline(
        config: ProjectConfig,
        extensionJars: List<Path>,
        outDir: Path,
        exportEnabled: Boolean,
        generatedSourcesOnly: Boolean,
        analysis: Boolean,
    ): PipelineResult = KeelRunnerAssembly.build(
        projectDir = projectDir,
        config = config,
        extensionFiles = extensionJars.map(Path::toFile),
        exportEnabled = exportEnabled,
        generatedSourcesOnly = generatedSourcesOnly,
        analysis = analysis,
        outDir = outDir,
    ).run(config)
}

/**
 * 运行前把共享层解析过的 source options 交给 runner：Provider 只看得到与入口无关的绝对路径。
 */
private class ConfigOverrideRunner(
    private val projectDir: Path,
    private val resolvedConfig: ProjectConfig,
    private val delegate: PipelineRunner,
    private val injectTypeManifestSources: Boolean,
) : PipelineRunner {
    override fun run(@Suppress("UNUSED_PARAMETER") config: ProjectConfig): PipelineResult =
        delegate.run(
            if (injectTypeManifestSources) {
                GeneratedSourcePaths.withTypeManifestSourceConfigs(resolvedConfig, projectDir)
            } else {
                resolvedConfig
            }
        )
}
