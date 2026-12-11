package com.only4.keel.plugin.pipeline.api

data class ProjectConfig(
    val basePackage: String = "",
    val layout: ProjectLayout = ProjectLayout.SINGLE_MODULE,
    // Module role -> repository-relative filesystem path.
    val modules: Map<String, String> = emptyMap(),
    val typeRegistry: TypeRegistryConfig = TypeRegistryConfig(),
    val analysis: AnalysisConfig = AnalysisConfig(),
    val database: DatabaseConfig = DatabaseConfig(),
    val regeneration: RegenerationConfig = RegenerationConfig(),
    val generators: Map<String, GeneratorConfig> = emptyMap(),
    val templates: TemplateConfig = TemplateConfig(
        preset = "ddd-default",
        overrideDirs = emptyList(),
        conflictPolicy = ConflictPolicy.SKIP,
    ),
    val artifactLayout: ArtifactLayoutConfig = ArtifactLayoutConfig(),
    val managedFields: ManagedFieldDefaultsConfig = ManagedFieldDefaultsConfig(),
    val pipelineExtensions: Map<String, PipelineExtensionConfig> = emptyMap(),
) {
    fun typeRegistryFqns(): Map<String, String> = typeRegistry.entries.mapValues { it.value.fqn }

    /**
     * 模块角色对应的仓库相对路径。single-module 布局里所有角色都落在项目根，返回空字符串。
     */
    fun moduleRootOrNull(role: String): String? =
        modules[role] ?: if (layout == ProjectLayout.SINGLE_MODULE) "" else null
}

data class ManagedFieldDefaultsConfig(
    val identifierDefaultPolicy: String = "identifier.uuid7",
    val columnPolicyDefaults: Map<String, String> = emptyMap(),
)

data class TypeRegistryConfig(
    val entries: Map<String, TypeRegistryEntry> = emptyMap(),
    val registryFile: String = "",
    val enumManifestFiles: List<String> = emptyList(),
    val valueObjectManifestFiles: List<String> = emptyList(),
)

data class TypeRegistryEntry(
    val fqn: String,
    val converter: TypeRegistryConverter = TypeRegistryConverter.nested(),
)

data class TypeRegistryConverter(
    val kind: TypeRegistryConverterKind,
    val fqn: String? = null,
) {
    companion object {
        fun none(): TypeRegistryConverter = TypeRegistryConverter(TypeRegistryConverterKind.NONE)

        fun nested(): TypeRegistryConverter = TypeRegistryConverter(TypeRegistryConverterKind.NESTED)

        fun explicit(fqn: String): TypeRegistryConverter =
            TypeRegistryConverter(TypeRegistryConverterKind.EXPLICIT, fqn)
    }
}

enum class TypeRegistryConverterKind {
    NONE,
    NESTED,
    EXPLICIT,
}

enum class ProjectLayout {
    SINGLE_MODULE,
    MULTI_MODULE,
}

data class PipelineExtensionConfig(
    val id: String,
    val contributions: Map<String, PipelineContributionConfig> = emptyMap(),
)

data class PipelineContributionConfig(
    val id: String,
    val options: Map<String, String> = emptyMap(),
)

data class ArtifactLayoutConfig(
    val aggregate: PackageLayout = PackageLayout("domain.aggregates"),
    val aggregateSchema: PackageLayout = PackageLayout("domain._share.meta"),
    val aggregateRepository: PackageLayout = PackageLayout("adapter.domain.repositories"),
    val aggregateSharedEnum: PackageLayout = PackageLayout(
        packageRoot = "domain",
        defaultPackage = "shared",
        packageSuffix = "enums",
    ),
    val designEndpoint: PackageLayout = PackageLayout("contract.endpoints"),
    val designEndpointHandler: PackageLayout = PackageLayout("adapter.endpoints"),
    val designCommand: PackageLayout = PackageLayout("application.commands"),
    val designQuery: PackageLayout = PackageLayout("application.queries"),
    val designCapability: PackageLayout = PackageLayout("application.capabilities"),
    val designQueryHandler: PackageLayout = PackageLayout("adapter.application.queries"),
    val designCapabilityHandler: PackageLayout = PackageLayout("adapter.application.capabilities"),
    val designDomainEvent: PackageLayout = PackageLayout(
        packageRoot = "domain.aggregates",
        packageSuffix = "events",
    ),
    val designDomainEventHandler: PackageLayout = PackageLayout(
        packageRoot = "application.subscribers.domain",
        packageSuffix = "",
    ),
    val designIntegrationEvent: PackageLayout = PackageLayout(
        packageRoot = "contract.events.integration",
        packageSuffix = "",
    ),
    val designIntegrationEventSubscriber: PackageLayout = PackageLayout(
        packageRoot = "application.subscribers.integration",
        packageSuffix = "",
    ),
    val designDomainServicePackage: PackageLayout = PackageLayout("domain.services"),
    val designDomainService: ArtifactLayoutRule = ArtifactLayoutRule("design/domain_service.kt.peb"),
    val valueObject: ArtifactLayoutRule = ArtifactLayoutRule("types/value-object"),
    val valueObjectJsonConverter: ArtifactLayoutRule = ArtifactLayoutRule("types/value-object-json-converter"),
)

data class ArtifactLayoutRule(
    val id: String,
)

data class PackageLayout(
    val packageRoot: String,
    val packageSuffix: String = "",
    val defaultPackage: String = "",
)

data class GeneratorConfig(
    val options: Map<String, Any?> = emptyMap(),
)

data class TemplateConfig(
    val preset: String,
    val overrideDirs: List<String>,
    val conflictPolicy: ConflictPolicy,
    val templateConflictPolicies: Map<String, ConflictPolicy> = emptyMap(),
)

enum class ConflictPolicy {
    SKIP,
    OVERWRITE,
    FAIL,
}

/**
 * 分析通道输入。它不属于生成输入：授权通道只有一个源（模型），
 * 分析通道读的是编译器产出的 IR 目录。
 */
data class AnalysisConfig(
    val inputDirs: List<String> = emptyList(),
    val projectDir: String? = null,
)

/**
 * 物理库方言。它是运行时事实，不属于模型：同一份模型可以在不同库上生成。
 * 缺省 `h2`，与 DDL 视图的默认目标一致。
 */
data class DatabaseConfig(
    val dialect: String = "h2",
)

/**
 * 再生成配置。`lockFile` 是项目根相对路径；`generatorHome` 缺省为 `~/.keel/generators`，
 * 用来按 lock 里的版本重放 Base。
 */
data class RegenerationConfig(
    val lockFile: String = "keel.lock",
    val generatorHome: String? = null,
)
