package com.only4.keel.plugin.pipeline.core

import com.only4.keel.plugin.pipeline.api.ArtifactAddonProvider
import com.only4.keel.plugin.pipeline.api.ManagedFieldPolicyProvider
import com.only4.keel.plugin.pipeline.api.PipelineContribution
import com.only4.keel.plugin.pipeline.api.PipelineContributionBinding
import com.only4.keel.plugin.pipeline.api.PipelineExtensionProvider
import com.only4.keel.plugin.pipeline.api.PipelineResult
import com.only4.keel.plugin.pipeline.api.PipelineRunner
import com.only4.keel.plugin.pipeline.api.ProjectConfig
import java.io.File
import java.net.URLClassLoader

class PipelineExtensionRuntime(
    val providers: List<PipelineExtensionProvider>,
    val contributions: List<PipelineContributionBinding<PipelineContribution>>,
    val artifactAddons: List<PipelineContributionBinding<ArtifactAddonProvider>>,
    val managedFieldPolicies: List<PipelineContributionBinding<ManagedFieldPolicyProvider>>,
    val addonTemplateClassLoaders: Map<String, ClassLoader>,
    val closeables: List<AutoCloseable>,
)

/**
 * 扩展 jar 装载失败（缺失 provider、id 冲突、SPI 版本不符等）。
 * 属于配置面错误，CLI 据此返回退出码 2。
 */
class PipelineExtensionLoadException(
    message: String,
    cause: Throwable? = null,
) : RuntimeException(message, cause)

fun emptyPipelineExtensionRuntime(): PipelineExtensionRuntime =
    PipelineExtensionRuntime(
        providers = emptyList(),
        contributions = emptyList(),
        artifactAddons = emptyList(),
        managedFieldPolicies = emptyList(),
        addonTemplateClassLoaders = emptyMap(),
        closeables = emptyList(),
    )

fun loadPipelineExtensionRuntime(
    files: Collection<File>,
    parent: ClassLoader,
    config: ProjectConfig = ProjectConfig(),
    classLoaderFactory: (Collection<File>, ClassLoader) -> URLClassLoader = PipelineExtensionLoader::classLoader,
    extensionLoader: (ClassLoader) -> LoadedPipelineExtensions = PipelineExtensionLoader::load,
    templateClassLoaderFactory: (ArtifactAddonProvider) -> URLClassLoader = PipelineExtensionLoader::templateClassLoader,
): PipelineExtensionRuntime {
    val builtInExtensionConfig = config.pipelineExtensions[KeelBuiltInPipelineExtensionProvider.ID]
    val externalConfig = config.copy(
        pipelineExtensions = config.pipelineExtensions - KeelBuiltInPipelineExtensionProvider.ID,
    )
    require(files.isNotEmpty() || externalConfig.pipelineExtensions.isEmpty()) {
        "Configured Pipeline Extensions are not installed: " +
            externalConfig.pipelineExtensions.keys.sorted().joinToString(", ")
    }
    val classLoader = files.takeIf { it.isNotEmpty() }?.let { classLoaderFactory(it, parent) }
    val builtInProviders = builtInExtensionConfig?.let {
        listOf(KeelBuiltInPipelineExtensionProvider(it.contributions.keys))
    }.orEmpty()
    val loaded = try {
        val providers = classLoader?.let(extensionLoader)?.providers.orEmpty() + builtInProviders
        PipelineExtensionLoader.validateAndBind(providers).also { extensions ->
            validatePipelineExtensionConfiguration(config, extensions)
        }
    } catch (failure: Throwable) {
        classLoader?.let { closeAfterLoadFailure(it, failure) }
        throw when (failure) {
            is IllegalArgumentException -> PipelineExtensionLoadException(failure.message ?: "invalid pipeline extension", failure)
            is java.util.ServiceConfigurationError -> PipelineExtensionLoadException(
                failure.message ?: "invalid pipeline extension service",
                failure,
            )

            else -> failure
        }
    }
    val closeables = mutableListOf<AutoCloseable>()
    classLoader?.let(closeables::add)
    val templateClassLoaders = linkedMapOf<String, ClassLoader>()
    try {
        loaded.artifactAddons.forEach { binding ->
            val provider = binding.contribution
            val templateClassLoader = templateClassLoaderFactory(provider)
            closeables += templateClassLoader
            templateClassLoaders[provider.id] = templateClassLoader
        }
    } catch (failure: Throwable) {
        closeAfterLoadFailure(closeables.asReversed(), failure)
        throw failure
    }
    return PipelineExtensionRuntime(
        providers = loaded.providers,
        contributions = loaded.contributions,
        artifactAddons = loaded.artifactAddons,
        managedFieldPolicies = loaded.managedFieldPolicies,
        addonTemplateClassLoaders = templateClassLoaders,
        closeables = closeables,
    )
}

fun validatePipelineExtensionConfiguration(
    config: ProjectConfig,
    loaded: LoadedPipelineExtensions,
) {
    val providersById = loaded.providers.associateBy { it.descriptor.id }
    val contributionsByExtension = loaded.contributions.groupBy { it.extensionId }
    config.pipelineExtensions.forEach { (extensionKey, extensionConfig) ->
        require(extensionKey == extensionConfig.id) {
            "Configured pipeline extension key does not match extension id: $extensionKey != ${extensionConfig.id}"
        }
        require(extensionKey in providersById) {
            "Configured pipeline extension is not loaded: $extensionKey"
        }
        val contributionIds = contributionsByExtension[extensionKey]
            .orEmpty()
            .map { binding -> PipelineExtensionLoader.contributionId(binding.contribution) }
            .toSet()
        extensionConfig.contributions.forEach { (contributionKey, contributionConfig) ->
            require(contributionKey == contributionConfig.id) {
                "Configured pipeline contribution key does not match contribution id in " +
                    "$extensionKey: $contributionKey != ${contributionConfig.id}"
            }
            require(contributionKey in contributionIds) {
                "Configured pipeline contribution is not loaded: $extensionKey/$contributionKey"
            }
        }
    }
}

fun PipelineExtensionRuntime.close() {
    var firstFailure: Throwable? = null
    closeables.asReversed().forEach { closeable ->
        try {
            closeable.close()
        } catch (failure: Throwable) {
            if (firstFailure == null) {
                firstFailure = failure
            } else {
                firstFailure.addSuppressed(failure)
            }
        }
    }
    firstFailure?.let { throw it }
}

private fun closeAfterLoadFailure(closeable: AutoCloseable, failure: Throwable) {
    closeAfterLoadFailure(listOf(closeable), failure)
}

private fun closeAfterLoadFailure(closeables: Iterable<AutoCloseable>, failure: Throwable) {
    closeables.forEach { closeable ->
        try {
            closeable.close()
        } catch (closeFailure: Throwable) {
            failure.addSuppressed(closeFailure)
        }
    }
}

fun PipelineRunner.closeAfterRun(runtime: PipelineExtensionRuntime): PipelineRunner =
    if (runtime.closeables.isEmpty()) {
        this
    } else {
        CloseablePipelineRunner(this, runtime.closeables)
    }

class CloseablePipelineRunner(
    private val delegate: PipelineRunner,
    private val closeables: List<AutoCloseable>,
) : PipelineRunner {
    override fun run(config: ProjectConfig): PipelineResult {
        var primaryFailure: Throwable? = null
        try {
            return delegate.run(config)
        } catch (failure: Throwable) {
            primaryFailure = failure
            throw failure
        } finally {
            closeAll(primaryFailure)
        }
    }

    private fun closeAll(primaryFailure: Throwable?) {
        var closeFailure: Throwable? = null
        closeables.asReversed().forEach { closeable ->
            try {
                closeable.close()
            } catch (failure: Throwable) {
                if (primaryFailure != null) {
                    primaryFailure.addSuppressed(failure)
                } else if (closeFailure == null) {
                    closeFailure = failure
                } else {
                    closeFailure.addSuppressed(failure)
                }
            }
        }
        if (primaryFailure == null && closeFailure != null) {
            throw closeFailure
        }
    }
}
