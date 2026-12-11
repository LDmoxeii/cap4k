package com.only4.keel.plugin.pipeline.api

class ArtifactLayoutResolver(
    private val basePackage: String,
    private val artifactLayout: ArtifactLayoutConfig = ArtifactLayoutConfig(),
) {

    init {
        validatePackageLayouts()
    }

    fun aggregateEntityPackage(entityPackage: String): String =
        packageFromLayout(artifactLayout.aggregate, entityPackage)

    fun aggregateSchemaPackage(entityPackage: String): String =
        packageFromLayout(artifactLayout.aggregateSchema, entityPackage)

    fun aggregateSchemaBasePackage(): String =
        joinPackage(basePackage, artifactLayout.aggregateSchema.packageRoot)

    fun aggregateRepositoryPackage(): String =
        packageFromLayout(artifactLayout.aggregateRepository, "")

    fun aggregateSharedEnumPackage(entityPackage: String): String =
        packageFromLayout(artifactLayout.aggregateSharedEnum, entityPackage)

    fun aggregateFactoryPackage(entityPackage: String): String =
        joinPackage(entityPackage, "factory")

    fun aggregateLocalEnumPackage(entityPackage: String): String =
        joinPackage(entityPackage, "enums")

    fun designEndpointPackage(designPackage: String): String =
        packageFromLayout(artifactLayout.designEndpoint, designPackage)

    fun designEndpointHandlerPackage(designPackage: String): String =
        packageFromLayout(artifactLayout.designEndpointHandler, designPackage)

    fun designCommandPackage(designPackage: String): String =
        packageFromLayout(artifactLayout.designCommand, designPackage)

    fun designQueryPackage(designPackage: String): String =
        packageFromLayout(artifactLayout.designQuery, designPackage)

    fun designCapabilityPackage(designPackage: String): String =
        packageFromLayout(artifactLayout.designCapability, designPackage)

    fun designQueryHandlerPackage(designPackage: String): String =
        packageFromLayout(artifactLayout.designQueryHandler, designPackage)

    fun designCapabilityHandlerPackage(designPackage: String): String =
        packageFromLayout(artifactLayout.designCapabilityHandler, designPackage)
    fun designDomainEventPackage(designPackage: String): String =
        packageFromLayout(artifactLayout.designDomainEvent, designPackage)

    fun designDomainEventHandlerPackage(designPackage: String): String =
        packageFromLayout(artifactLayout.designDomainEventHandler, designPackage)

    fun designIntegrationEventPackage(variant: String, designPackage: String): String {
        require(variant == "inbound" || variant == "outbound") {
            "integration-event variant must be inbound or outbound: $variant"
        }
        return packageFromLayout(artifactLayout.designIntegrationEvent, joinPackage(variant, designPackage))
    }

    fun designIntegrationEventSubscriberPackage(): String =
        packageFromLayout(artifactLayout.designIntegrationEventSubscriber, "")

    fun designDomainServicePackage(designPackage: String): String =
        packageFromLayout(artifactLayout.designDomainServicePackage, designPackage)

    fun kotlinSourcePath(moduleRoot: String, packageName: String, typeName: String): String =
        joinPath(
            kotlinSourceRoot(moduleRoot),
            packageName.replace('.', '/'),
            "$typeName.kt",
        )

    fun kotlinSourceRoot(moduleRoot: String): String =
        joinPath(moduleRoot, "src/main/kotlin")

    fun generatedKotlinSourceRoot(moduleRoot: String): String =
        joinPath(moduleRoot, "build/generated/keel/main/kotlin")

    fun generatedResourceRoot(moduleRoot: String): String =
        joinPath(moduleRoot, "build/generated/keel/main/resources")

    fun generatedKotlinSourcePath(moduleRoot: String, packageName: String, typeName: String): String =
        joinPath(
            generatedKotlinSourceRoot(moduleRoot),
            packageName.replace('.', '/'),
            "$typeName.kt",
        )

    fun projectResourcePath(outputRoot: String, relativeFileName: String): String =
        joinPath(outputRoot, relativeFileName)

    private fun packageFromLayout(layout: PackageLayout, packageName: String): String =
        joinPackage(
            basePackage,
            layout.packageRoot,
            packageName.ifBlank { layout.defaultPackage },
            layout.packageSuffix,
        )

    private fun validatePackageLayouts() {
        validatePackageFragment(basePackage, "basePackage", allowBlank = false)
        packageLayouts().forEach { (name, layout) ->
            validatePackageFragment(layout.packageRoot, "layout.$name.packageRoot")
            validatePackageFragment(layout.packageSuffix, "layout.$name.packageSuffix")
            validatePackageFragment(layout.defaultPackage, "layout.$name.defaultPackage")
        }
    }

    private fun packageLayouts(): List<Pair<String, PackageLayout>> = listOf(
        "aggregate" to artifactLayout.aggregate,
        "aggregateSchema" to artifactLayout.aggregateSchema,
        "aggregateRepository" to artifactLayout.aggregateRepository,
        "aggregateSharedEnum" to artifactLayout.aggregateSharedEnum,
        "designEndpoint" to artifactLayout.designEndpoint,
        "designCommand" to artifactLayout.designCommand,
        "designQuery" to artifactLayout.designQuery,
        "designCapability" to artifactLayout.designCapability,
        "designQueryHandler" to artifactLayout.designQueryHandler,
        "designCapabilityHandler" to artifactLayout.designCapabilityHandler,
        "designDomainEvent" to artifactLayout.designDomainEvent,
        "designDomainEventHandler" to artifactLayout.designDomainEventHandler,
        "designIntegrationEvent" to artifactLayout.designIntegrationEvent,
        "designIntegrationEventSubscriber" to artifactLayout.designIntegrationEventSubscriber,
        "designDomainServicePackage" to artifactLayout.designDomainServicePackage,
    )

    companion object {
        const val FLOW_OUTPUT_ROOT: String = "build/keel/views/flows"

        private val packageFragmentRegex = Regex("[A-Za-z_][A-Za-z0-9_]*(\\.[A-Za-z_][A-Za-z0-9_]*)*")

        fun joinPackage(vararg fragments: String): String =
            fragments
                .map { it.trim('.') }
                .filter { it.isNotBlank() }
                .joinToString(".")

        fun joinPath(vararg fragments: String): String =
            fragments
                .map { it.replace('\\', '/').trim('/') }
                .filter { it.isNotBlank() }
                .joinToString("/")

        fun validatePackageFragment(value: String, label: String, allowBlank: Boolean = true): String {
            if (allowBlank && value.isBlank()) {
                return value
            }
            require(packageFragmentRegex.matches(value)) {
                "$label must be a valid relative Kotlin package fragment: $value"
            }
            return value
        }

    }
}
