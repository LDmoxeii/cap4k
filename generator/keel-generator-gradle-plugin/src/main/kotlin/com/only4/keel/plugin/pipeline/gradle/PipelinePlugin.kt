package com.only4.keel.plugin.pipeline.gradle

import com.only4.keel.plugin.pipeline.api.ArtifactLayoutResolver
import com.only4.keel.plugin.pipeline.api.ArtifactOutputKind
import com.only4.keel.plugin.pipeline.api.ArtifactPlanItem
import com.only4.keel.plugin.pipeline.api.GeneratorConfig
import com.only4.keel.plugin.pipeline.api.GeneratorProvider
import com.only4.keel.plugin.pipeline.api.PipelineCapabilityDescriptor
import com.only4.keel.plugin.pipeline.api.PipelinePublicTasks
import com.only4.keel.plugin.pipeline.api.PipelineRunner
import com.only4.keel.plugin.pipeline.api.ProjectConfig
import com.only4.keel.plugin.pipeline.api.SourceConfig
import com.only4.keel.plugin.pipeline.api.SourceProvider
import com.only4.keel.plugin.pipeline.config.KeelConfigLoader
import com.only4.keel.plugin.pipeline.core.GeneratedSourcePaths
import com.only4.keel.plugin.pipeline.core.KeelPipeline
import com.only4.keel.plugin.pipeline.core.KeelRunnerAssembly
import com.only4.keel.plugin.pipeline.core.PipelineExtensionRuntime
import com.only4.keel.plugin.pipeline.core.PipelineTaskScopes
import com.only4.keel.plugin.pipeline.core.loadPipelineExtensionRuntime
import com.only4.keel.plugin.pipeline.json.PipelineJson
import com.only4.keel.plugin.pipeline.source.valueobject.ValueObjectManifestSourceProvider
import org.gradle.api.NamedDomainObjectContainer
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.api.Task
import org.gradle.api.file.FileCollection
import org.gradle.api.tasks.SourceSetContainer
import org.gradle.api.tasks.TaskProvider
import java.io.File
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.security.MessageDigest

class PipelinePlugin : Plugin<Project> {
    override fun apply(project: Project) {
        project.configurations.create(KEEL_PIPELINE_CONFIGURATION_NAME) { configuration ->
            configuration.isCanBeConsumed = false
            configuration.isCanBeResolved = true
            configuration.description = "Build-time Keel Pipeline Extension dependencies."
        }

        val planTask = project.tasks.register(PipelinePublicTasks.PLAN, KeelPlanTask::class.java) { task ->
            task.group = KEEL_TASK_GROUP
            task.description = "Plans Keel pipeline artifacts."
        }
        val generateTask = project.tasks.register(PipelinePublicTasks.GENERATE, KeelGenerateTask::class.java) { task ->
            task.group = KEEL_TASK_GROUP
            task.description = "Generates artifacts from the Keel pipeline."
        }
        val generateSourcesTask = project.tasks.register(
            PipelinePublicTasks.GENERATE_SOURCES,
            KeelGenerateSourcesTask::class.java,
        ) { task ->
            task.group = KEEL_TASK_GROUP
            task.description = "Generates build-owned Kotlin sources from the Keel pipeline."
        }
        val analysisPlanTask = project.tasks.register(
            PipelinePublicTasks.ANALYSIS_PLAN,
            KeelAnalysisPlanTask::class.java,
        ) { task ->
            task.group = KEEL_TASK_GROUP
            task.description = "Plans Keel analysis export artifacts."
        }
        val analysisGenerateTask = project.tasks.register(
            PipelinePublicTasks.ANALYSIS_GENERATE,
            KeelAnalysisGenerateTask::class.java,
        ) { task ->
            task.group = KEEL_TASK_GROUP
            task.description = "Generates artifacts from analysis snapshots."
        }
        project.tasks.register(PipelinePublicTasks.AGENT_SNAPSHOT, KeelAgentSnapshotTask::class.java) { task ->
            task.group = KEEL_TASK_GROUP
            task.description = "Writes a read-only, manifest-first Keel project snapshot for agents."
        }

        project.gradle.projectsEvaluated {
            val config = try {
                keelProjectConfig(project)
            } catch (failure: RuntimeException) {
                project.logger.info(
                    "Keel dependency inference was skipped because project configuration is invalid; " +
                        "task execution will report the validation failure: ${failure.message}"
                )
                return@projectsEvaluated
            }
            if (!shouldInferPipelineDependencies(config)) {
                return@projectsEvaluated
            }
            ensureAggregateDomainJpaDependency(project, config)
            ensureAggregateProjectionAdapterJpaDependency(project, config)
            ensureEnumManifestDomainDependencies(project, config)
            ensureValueObjectDomainDependencies(project, config)
            ensureAnalysisMetadataCompileOnlyDependencies(project, config)
            val inferredSourceDependencies = inferSourceDependencies(project, config)
            if (inferredSourceDependencies.isNotEmpty()) {
                planTask.configure { task -> task.dependsOn(inferredSourceDependencies) }
                generateTask.configure { task -> task.dependsOn(inferredSourceDependencies) }
            }
            val generatedSourceConfig = generatedSourceTaskConfig(config)
            val inferredGeneratedSourceDependencies = inferSourceDependencies(project, generatedSourceConfig)
            if (inferredGeneratedSourceDependencies.isNotEmpty()) {
                generateSourcesTask.configure { task -> task.dependsOn(inferredGeneratedSourceDependencies) }
            }
            registerGeneratedKotlinSourceSets(project.rootProject, config)
            wireGeneratedSourceCompilation(project.rootProject, config, generateSourcesTask)
            val inferredAnalysisDependencies = inferAnalysisDependencies(project, config)
            if (inferredAnalysisDependencies.isNotEmpty()) {
                analysisPlanTask.configure { task -> task.dependsOn(inferredAnalysisDependencies) }
                analysisGenerateTask.configure { task -> task.dependsOn(inferredAnalysisDependencies) }
            }
        }
    }
}

internal const val KEEL_TASK_GROUP = "keel"

internal fun keelProjectConfig(project: Project): ProjectConfig =
    KeelConfigLoader.load(project.projectDir.toPath().toAbsolutePath().normalize()).config

internal fun shouldInferPipelineDependencies(config: ProjectConfig): Boolean =
    config.sources.isNotEmpty() ||
        config.generators.isNotEmpty() ||
        config.basePackage.isNotBlank()

private const val KEEL_ANALYSIS_METADATA_GROUP = "io.github.ldmoxeii"
private const val KEEL_ANALYSIS_METADATA_NAME = "keel-analyzer-metadata"
private const val JAKARTA_PERSISTENCE_GROUP = "jakarta.persistence"
private const val JAKARTA_PERSISTENCE_NAME = "jakarta.persistence-api"
private const val JAKARTA_PERSISTENCE_COORDINATE = "$JAKARTA_PERSISTENCE_GROUP:$JAKARTA_PERSISTENCE_NAME:3.1.0"
private const val JACKSON_ANNOTATIONS_GROUP = "com.fasterxml.jackson.core"
private const val JACKSON_ANNOTATIONS_NAME = "jackson-annotations"
private const val JACKSON_ANNOTATIONS_COORDINATE = "$JACKSON_ANNOTATIONS_GROUP:$JACKSON_ANNOTATIONS_NAME:2.17.2"
private const val JACKSON_DATABIND_GROUP = "com.fasterxml.jackson.core"
private const val JACKSON_DATABIND_NAME = "jackson-databind"
private const val JACKSON_DATABIND_COORDINATE = "$JACKSON_DATABIND_GROUP:$JACKSON_DATABIND_NAME:2.17.2"
private const val JACKSON_MODULE_KOTLIN_GROUP = "com.fasterxml.jackson.module"
private const val JACKSON_MODULE_KOTLIN_NAME = "jackson-module-kotlin"
private const val JACKSON_MODULE_KOTLIN_COORDINATE =
    "$JACKSON_MODULE_KOTLIN_GROUP:$JACKSON_MODULE_KOTLIN_NAME:2.17.2"
private const val KEEL_PIPELINE_CONFIGURATION_NAME = "keelPipeline"
private const val GENERATED_SOURCE_MANAGED_ROOTS_STATE_VERSION = 1
private const val GENERATED_SOURCE_MANAGED_ROOTS_STATE_PATH = "keel/generated-source-managed-roots.json"
private val GENERATED_SOURCE_MANAGED_ROLES = setOf("domain", "adapter", "endpoint-client", "endpoint-client-resources")
private val GENERATED_OUTPUT_KINDS = setOf(ArtifactOutputKind.GENERATED_SOURCE, ArtifactOutputKind.GENERATED_RESOURCE)

internal fun pipelineExtensionClasspath(project: Project): FileCollection =
    project.configurations.findByName(KEEL_PIPELINE_CONFIGURATION_NAME)
        ?: project.files()

internal fun sourceTaskConfig(config: ProjectConfig): ProjectConfig = PipelineTaskScopes.sourceTaskConfig(config)

internal fun generatedSourceTaskConfig(config: ProjectConfig): ProjectConfig =
    PipelineTaskScopes.generatedSourceTaskConfig(config)

internal fun analysisTaskConfig(config: ProjectConfig): ProjectConfig = PipelineTaskScopes.analysisTaskConfig(config)

internal fun ensureAggregateDomainJpaDependency(project: Project, config: ProjectConfig) {
    if ("aggregate" !in config.generators) {
        return
    }
    ensureJpaDependency(project, config, moduleRole = "domain")
    ensureJacksonAnnotationsDependency(project, config, moduleRole = "domain")
    ensureJacksonDatabindDependency(project, config, moduleRole = "domain")
}

internal fun ensureAggregateProjectionAdapterJpaDependency(project: Project, config: ProjectConfig) {
    if ("aggregate-projection" !in config.generators) {
        return
    }
    ensureJpaDependency(project, config, moduleRole = "adapter")
}

internal fun ensureEnumManifestDomainDependencies(project: Project, config: ProjectConfig) {
    if ("enum-manifest" !in config.sources && config.typeRegistry.enumManifestFiles.isEmpty()) {
        return
    }
    ensureJpaDependency(project, config, moduleRole = "domain")
}

internal fun ensureValueObjectDomainDependencies(project: Project, config: ProjectConfig) {
    if (!hasJsonValueObjectPersistenceProjection(project, config)) {
        return
    }
    ensureJpaDependency(project, config, moduleRole = "domain")
    ensureJacksonDatabindDependency(project, config, moduleRole = "domain")
    ensureJacksonModuleKotlinDependency(project, config, moduleRole = "domain")
}

internal fun ensureAnalysisMetadataCompileOnlyDependencies(project: Project, config: ProjectConfig) {
    val moduleRoles = analysisMetadataModuleRoles(config)
    if (moduleRoles.isEmpty()) {
        return
    }
    val coordinate = analysisMetadataCoordinate()
    moduleRoles.forEach { moduleRole ->
        ensureCompileOnlyModuleDependency(
            project = project,
            config = config,
            moduleRole = moduleRole,
            group = KEEL_ANALYSIS_METADATA_GROUP,
            name = KEEL_ANALYSIS_METADATA_NAME,
            coordinate = coordinate,
        )
    }
}

internal fun analysisMetadataModuleRoles(config: ProjectConfig): Set<String> {
    val roles = linkedSetOf<String>()
    if ("design-json" in config.sources) {
        roles += "domain"
        roles += "application"
        roles += "adapter"
    }
    if ("enum-manifest" in config.sources || config.typeRegistry.enumManifestFiles.isNotEmpty()) {
        roles += "domain"
    }
    if ("value-object-manifest" in config.sources || config.typeRegistry.valueObjectManifestFiles.isNotEmpty()) {
        roles += "domain"
    }
    if ("aggregate" in config.generators) {
        roles += "domain"
        roles += "adapter"
    }
    if ("aggregate-projection" in config.generators) {
        roles += "adapter"
    }
    return roles.filterTo(linkedSetOf()) { role -> config.moduleRootOrNull(role) != null }
}

private fun hasJsonValueObjectPersistenceProjection(project: Project, config: ProjectConfig): Boolean {
    val source = config.sources["value-object-manifest"]
    val configuredFiles = source?.options?.get("files").asStringList()
    val files = configuredFiles
        .ifEmpty { config.typeRegistry.valueObjectManifestFiles }
        .map { path -> project.file(path).toPath() }
    if (files.isEmpty()) {
        return false
    }
    return ValueObjectManifestSourceProvider()
        .load(files)
        .declarations
        .any { declaration -> declaration.persistence?.kind.equals("json", ignoreCase = true) }
}

private fun ensureJpaDependency(project: Project, config: ProjectConfig, moduleRole: String) {
    ensureImplementationDependency(
        project = project,
        config = config,
        moduleRole = moduleRole,
        group = JAKARTA_PERSISTENCE_GROUP,
        name = JAKARTA_PERSISTENCE_NAME,
        coordinate = JAKARTA_PERSISTENCE_COORDINATE,
    )
}

private fun ensureJacksonAnnotationsDependency(project: Project, config: ProjectConfig, moduleRole: String) {
    ensureImplementationDependency(
        project = project,
        config = config,
        moduleRole = moduleRole,
        group = JACKSON_ANNOTATIONS_GROUP,
        name = JACKSON_ANNOTATIONS_NAME,
        coordinate = JACKSON_ANNOTATIONS_COORDINATE,
    )
}

private fun ensureJacksonDatabindDependency(project: Project, config: ProjectConfig, moduleRole: String) {
    ensureImplementationDependency(
        project = project,
        config = config,
        moduleRole = moduleRole,
        group = JACKSON_DATABIND_GROUP,
        name = JACKSON_DATABIND_NAME,
        coordinate = JACKSON_DATABIND_COORDINATE,
    )
}

private fun ensureJacksonModuleKotlinDependency(project: Project, config: ProjectConfig, moduleRole: String) {
    ensureImplementationDependency(
        project = project,
        config = config,
        moduleRole = moduleRole,
        group = JACKSON_MODULE_KOTLIN_GROUP,
        name = JACKSON_MODULE_KOTLIN_NAME,
        coordinate = JACKSON_MODULE_KOTLIN_COORDINATE,
    )
}

private fun analysisMetadataCoordinate(): String {
    val version = PipelinePlugin::class.java.`package`.implementationVersion
        ?.takeIf { value -> value.isNotBlank() }
        ?: "development"
    return "$KEEL_ANALYSIS_METADATA_GROUP:$KEEL_ANALYSIS_METADATA_NAME:$version"
}

private fun ensureCompileOnlyModuleDependency(
    project: Project,
    config: ProjectConfig,
    moduleRole: String,
    group: String,
    name: String,
    coordinate: String,
) {
    val modulePath = config.moduleRootOrNull(moduleRole) ?: return
    val moduleProject = resolveModuleProject(project.rootProject, modulePath) ?: return
    val compileOnlyConfiguration = moduleProject.configurations.findByName("compileOnly") ?: return
    val hasDependency = compileOnlyConfiguration.dependencies.any { dependency ->
        dependency.group == group && dependency.name == name
    }
    if (!hasDependency) {
        moduleProject.dependencies.add("compileOnly", coordinate)
    }
}

private fun ensureImplementationDependency(
    project: Project,
    config: ProjectConfig,
    moduleRole: String,
    group: String,
    name: String,
    coordinate: String,
) {
    val modulePath = config.moduleRootOrNull(moduleRole) ?: return
    val moduleProject = resolveModuleProject(project.rootProject, modulePath) ?: return
    val implementationConfiguration = moduleProject.configurations.findByName("implementation") ?: return
    val hasDependency = implementationConfiguration.dependencies.any { dependency ->
        dependency.group == group && dependency.name == name
    }
    if (!hasDependency) {
        moduleProject.dependencies.add("implementation", coordinate)
    }
}

internal fun generatedSourceModuleRoles(config: ProjectConfig): Set<String> {
    val roles = linkedSetOf<String>()
    val aggregate = config.generators["aggregate"]
    if (aggregate != null) {
        roles += "domain"
        roles += "adapter"
    }
    if ("aggregate-projection" in config.generators) {
        roles += "adapter"
    }
    if ("value-object-manifest" in config.sources || config.typeRegistry.valueObjectManifestFiles.isNotEmpty()) {
        roles += "domain"
    }
    if ("endpoint-rpc" in config.generators) {
        roles += "adapter"
        roles += "endpoint-client"
    }
    return roles.filterTo(linkedSetOf()) { role -> config.moduleRootOrNull(role) != null }
}

internal fun generatedKotlinSourceRoot(config: ProjectConfig, moduleRole: String): String {
    val moduleRoot = requireNotNull(config.moduleRootOrNull(moduleRole)) {
        "$moduleRole module is required"
    }
    return ArtifactLayoutResolver(config.basePackage, config.artifactLayout)
        .generatedKotlinSourceRoot(moduleRoot)
}

internal fun resolvedGeneratedKotlinSourceRoot(
    rootProject: Project,
    config: ProjectConfig,
    moduleRole: String,
): String? =
    generatedKotlinSourceDirectory(rootProject, config, moduleRole)
        ?.toRootRelativeSlash(rootProject)

internal fun generatedSourceOutputDirectories(rootProject: Project, config: ProjectConfig): List<File> = buildList {
    generatedSourceModuleRoles(config).mapNotNullTo(this) { role ->
        generatedKotlinSourceDirectory(rootProject, config, role)
    }
    if ("endpoint-rpc" in config.generators) {
        generatedResourceDirectory(rootProject, config, "endpoint-client")?.let(::add)
    }
}

internal fun generatedSourceManagedOutputDirectories(rootProject: Project, config: ProjectConfig): List<File> =
    (generatedSourceOutputDirectories(rootProject, config) + readManagedGeneratedSourceOutputDirectories(rootProject))
        .distinctBy { directory -> directory.canonicalFile.path }

internal fun cleanGeneratedSourceOutputDirectories(rootProject: Project, config: ProjectConfig) {
    generatedSourceManagedOutputDirectories(rootProject, config).forEach { outputDirectory ->
        validateGeneratedSourceCleanupTarget(rootProject, outputDirectory)
        rootProject.delete(outputDirectory)
    }
}

internal fun ensureGeneratedSourceOutputDirectories(rootProject: Project, config: ProjectConfig) {
    generatedSourceOutputDirectories(rootProject, config).forEach { outputDirectory ->
        require(outputDirectory.mkdirs() || outputDirectory.isDirectory) {
            "Failed to create Keel generated Kotlin source root: ${outputDirectory.absolutePath}"
        }
    }
}

internal fun recordManagedGeneratedSourceOutputDirectories(rootProject: Project, config: ProjectConfig) {
    val roots = buildMap {
        generatedSourceModuleRoles(config).sorted().forEach { role ->
            generatedKotlinSourceDirectory(rootProject, config, role)
                ?.let { directory -> put(role, directory.toRootRelativeSlash(rootProject)) }
        }
        if ("endpoint-rpc" in config.generators) {
            generatedResourceDirectory(rootProject, config, "endpoint-client")
                ?.let { directory -> put("endpoint-client-resources", directory.toRootRelativeSlash(rootProject)) }
        }
    }
    val stateFile = generatedSourceManagedRootsStateFile(rootProject)
    require(stateFile.parentFile.mkdirs() || stateFile.parentFile.isDirectory) {
        "Failed to create Keel generated source state directory: ${stateFile.parentFile.absolutePath}"
    }
    val mapper = PipelineJson.newMapper()
    val content = PipelineJson.prettyWriter(mapper)
        .writeValueAsString(GeneratedSourceManagedRootsState(roots = roots)) + "\n"
    val temporaryFile = File(stateFile.parentFile, ".${stateFile.name}.tmp")
    temporaryFile.writeText(content, Charsets.UTF_8)
    try {
        Files.move(
            temporaryFile.toPath(),
            stateFile.toPath(),
            StandardCopyOption.ATOMIC_MOVE,
            StandardCopyOption.REPLACE_EXISTING,
        )
    } catch (_: AtomicMoveNotSupportedException) {
        Files.move(temporaryFile.toPath(), stateFile.toPath(), StandardCopyOption.REPLACE_EXISTING)
    }
}

internal fun generatedSourceManagedRootsStateFile(rootProject: Project): File =
    rootProject.layout.buildDirectory.file(GENERATED_SOURCE_MANAGED_ROOTS_STATE_PATH).get().asFile

internal fun readManagedGeneratedSourceOutputRoots(rootProject: Project): Map<String, String> {
    val stateFile = generatedSourceManagedRootsStateFile(rootProject)
    if (!stateFile.isFile) return emptyMap()
    val state = try {
        requireNotNull(
            PipelineJson.newMapper().readValue(
                stateFile.readText(Charsets.UTF_8),
                GeneratedSourceManagedRootsState::class.java,
            )
        ) {
            "Managed-root state must contain a JSON object"
        }
    } catch (ex: RuntimeException) {
        throw IllegalStateException("Invalid Keel generated source managed-root state: ${stateFile.absolutePath}", ex)
    }
    require(state.version == GENERATED_SOURCE_MANAGED_ROOTS_STATE_VERSION) {
        "Unsupported Keel generated source managed-root state version ${state.version}: ${stateFile.absolutePath}"
    }
    val roots = requireNotNull(state.roots) {
        "Invalid Keel generated source managed-root state without roots: ${stateFile.absolutePath}"
    }
    return roots.toSortedMap().mapValues { (role, relativePath) ->
        require(role in GENERATED_SOURCE_MANAGED_ROLES) {
            "Invalid Keel generated source managed role $role in ${stateFile.absolutePath}"
        }
        val path = Path.of(relativePath).normalize()
        require(relativePath.isNotBlank() && !path.isAbsolute && path.root == null &&
            (path.nameCount == 0 || path.getName(0).toString() != "..")) {
            "Invalid Keel generated source managed root for $role: $relativePath"
        }
        rootProject.projectDir.resolve(path.toString()).also { outputDirectory ->
            validateGeneratedSourceCleanupTarget(rootProject, outputDirectory)
        }.toRootRelativeSlash(rootProject)
    }
}

private fun readManagedGeneratedSourceOutputDirectories(rootProject: Project): List<File> =
    readManagedGeneratedSourceOutputRoots(rootProject).values.map { path -> rootProject.file(path) }

private fun validateGeneratedSourceCleanupTarget(rootProject: Project, outputDirectory: File) {
    val rootPath = rootProject.projectDir.canonicalFile.toPath().normalize()
    val normalized = outputDirectory.canonicalFile.toPath().normalize()
    require(normalized.startsWith(rootPath)) {
        "Generated source cleanup target must stay under the root project directory: $normalized"
    }
    require(
        normalized.endsWith(Path.of("build", "generated", "keel", "main", "kotlin")) ||
            normalized.endsWith(Path.of("build", "generated", "keel", "main", "resources"))
    ) {
        "Generated output cleanup target is not a Keel generated root: " + normalized
    }
}

private data class GeneratedSourceManagedRootsState(
    val version: Int = GENERATED_SOURCE_MANAGED_ROOTS_STATE_VERSION,
    val roots: Map<String, String>? = emptyMap(),
)

private fun generatedKotlinSourceDirectory(rootProject: Project, config: ProjectConfig, moduleRole: String): File? {
    val modulePath = config.moduleRootOrNull(moduleRole) ?: return null
    val moduleProject = resolveModuleProject(rootProject, modulePath) ?: return null
    return moduleProject.layout.buildDirectory.dir("generated/keel/main/kotlin").get().asFile
}

private fun generatedResourceDirectory(rootProject: Project, config: ProjectConfig, moduleRole: String): File? {
    val modulePath = config.moduleRootOrNull(moduleRole) ?: return null
    val moduleProject = resolveModuleProject(rootProject, modulePath) ?: return null
    return moduleProject.layout.buildDirectory.dir("generated/keel/main/resources").get().asFile
}

internal fun registerGeneratedKotlinSourceSets(rootProject: Project, config: ProjectConfig) {
    generatedSourceModuleRoles(config).forEach { role ->
        val modulePath = config.moduleRootOrNull(role) ?: return@forEach
        val moduleProject = resolveModuleProject(rootProject, modulePath) ?: return@forEach
        moduleProject.plugins.withId("org.jetbrains.kotlin.jvm") {
            registerGeneratedKotlinSourceDir(moduleProject)
        }
        if (role == "endpoint-client" && "endpoint-rpc" in config.generators) {
            moduleProject.plugins.withId("java") {
                registerGeneratedResourceDir(moduleProject)
            }
        }
    }
}

private fun registerGeneratedResourceDir(moduleProject: Project) {
    moduleProject.extensions.getByType(SourceSetContainer::class.java)
        .named("main") { sourceSet ->
            sourceSet.resources.srcDir(moduleProject.layout.buildDirectory.dir("generated/keel/main/resources"))
        }
}

private fun registerGeneratedKotlinSourceDir(moduleProject: Project) {
    val kotlinExtension = moduleProject.extensions.findByName("kotlin") ?: return
    val sourceSets = kotlinExtension.javaClass.methods
        .singleOrNull { method -> method.name == "getSourceSets" && method.parameterCount == 0 }
        ?.invoke(kotlinExtension) as? NamedDomainObjectContainer<*>
        ?: return
    sourceSets.named("main").configure { sourceSet ->
        val kotlinSourceDirectorySet = sourceSet.javaClass.methods
            .singleOrNull { method -> method.name == "getKotlin" && method.parameterCount == 0 }
            ?.invoke(sourceSet)
            ?: return@configure
        val srcDir = kotlinSourceDirectorySet.javaClass.methods
            .firstOrNull { method -> method.name == "srcDir" && method.parameterCount == 1 }
            ?: return@configure
        srcDir.invoke(kotlinSourceDirectorySet, moduleProject.layout.buildDirectory.dir("generated/keel/main/kotlin"))
    }
}

internal fun wireGeneratedSourceCompilation(
    rootProject: Project,
    config: ProjectConfig,
    generateSourcesTask: TaskProvider<out Task>,
) {
    (config.modules.keys + generatedSourceModuleRoles(config)).forEach { role ->
        val modulePath = config.moduleRootOrNull(role) ?: return@forEach
        val moduleProject = resolveModuleProject(rootProject, modulePath) ?: return@forEach
        val consumerTaskNames = if (role == "endpoint-client" && "endpoint-rpc" in config.generators) {
            GENERATED_SOURCE_AND_RESOURCE_CONSUMER_TASK_NAMES
        } else {
            GENERATED_SOURCE_CONSUMER_TASK_NAMES
        }
        moduleProject.tasks.matching { it.name in consumerTaskNames }.configureEach { task ->
            task.dependsOn(generateSourcesTask)
        }
    }
}

private val GENERATED_SOURCE_CONSUMER_TASK_NAMES = setOf("compileKotlin")
private val GENERATED_SOURCE_AND_RESOURCE_CONSUMER_TASK_NAMES = setOf("compileKotlin", "processResources")

internal fun inferDependencies(project: Project, config: ProjectConfig): List<Task> {
    val mergedDependencies = linkedSetOf<Task>()
    mergedDependencies += inferSourceDependencies(project, config)
    mergedDependencies += inferAnalysisDependencies(project, config)
    return mergedDependencies.toList()
}

internal fun inferSourceDependencies(
    @Suppress("UNUSED_PARAMETER") project: Project,
    @Suppress("UNUSED_PARAMETER") config: ProjectConfig,
): List<Task> {
    return emptyList()
}

internal fun inferAnalysisDependencies(project: Project, config: ProjectConfig): List<Task> {
    val inferredDependencies = linkedSetOf<Task>()
    val allProjects = project.rootProject.allprojects
    val shouldDependOnCompileKotlin = config.sources.containsKey("ir-analysis")
    if (shouldDependOnCompileKotlin) {
        val inputDirs = config.sources["ir-analysis"]
            ?.options
            ?.get("inputDirs")
            .asStringList()
        inputDirs.forEach { inputDir ->
            val resolvedInputDir = Path.of(inputDir).let { path ->
                if (path.isAbsolute) {
                    path
                } else {
                    project.projectDir.toPath().resolve(path)
                }
            }.toAbsolutePath().normalize()
            inferredDependencies += relevantTasksForInputDir(allProjects, resolvedInputDir, "compileKotlin")
        }
    }

    return inferredDependencies.toList()
}

private fun relevantTasksForInputDir(
    allProjects: Iterable<Project>,
    inputDir: Path,
    taskName: String,
): List<Task> {
    return allProjects.mapNotNull { candidate ->
        val task = candidate.tasks.findByName(taskName) ?: return@mapNotNull null
        val candidateBuildDir = candidate.layout.buildDirectory.get().asFile.toPath().toAbsolutePath().normalize()
        if (inputDir.startsWith(candidateBuildDir)) {
            task
        } else {
            null
        }
    }
}

internal fun resolveModuleProject(rootProject: Project, modulePath: String): Project? {
    val normalizedModulePath = modulePath.trim()
    if (normalizedModulePath.isEmpty()) {
        return rootProject
    }

    val gradleProjectPath = normalizedModulePath.toGradleProjectPath()
    rootProject.findProject(gradleProjectPath)?.let { return it }

    val normalizedRelativePath = normalizedModulePath.trimStart(':')
        .replace(':', '/')
        .replace('\\', '/')
    if (normalizedRelativePath.isEmpty()) {
        return rootProject
    }

    val expectedProjectDir = rootProject.projectDir.toPath().toAbsolutePath().normalize()
        .resolve(normalizedRelativePath)
        .normalize()
    return rootProject.allprojects.firstOrNull { candidate ->
        candidate.projectDir.toPath().toAbsolutePath().normalize() == expectedProjectDir
    }
}

private fun String.toGradleProjectPath(): String {
    val normalized = trim()
    if (normalized.startsWith(":")) {
        return normalized
    }
    val modulePath = normalized.trim('/').replace('\\', '/').replace('/', ':')
    return if (modulePath.isEmpty()) ":" else ":$modulePath"
}

private fun Any?.asStringList(): List<String> =
    when (this) {
        null -> emptyList()
        is Iterable<*> -> this.mapNotNull { it?.toString() }
        is Array<*> -> this.mapNotNull { it?.toString() }
        else -> listOf(this.toString())
    }

internal fun generatedSourceTaskInputSnapshot(rootProject: Project, config: ProjectConfig): String {
    val generatedRoots = generatedSourceModuleRoles(config)
        .sorted()
        .associateWith { role -> resolvedGeneratedKotlinSourceRoot(rootProject, config, role).orEmpty() }
    return PipelineJson.newMapper(includeNulls = true)
        .writeValueAsString(
            linkedMapOf(
                "basePackage" to config.basePackage,
                "modules" to config.modules.toSortedMap(),
                "typeRegistry" to linkedMapOf(
                    "entries" to config.typeRegistry.entries.toSortedMap(),
                    "registryFile" to config.typeRegistry.registryFile,
                ),
                "sources" to linkedMapOf(
                    "db" to sanitizedDbSourceSnapshot(config.sources["db"]),
                    "valueObjectManifest" to sanitizedFileSourceSnapshot(
                        config.sources["value-object-manifest"]
                    ),
                ),
                "typeManifests" to linkedMapOf(
                    "enumManifestFiles" to config.typeRegistry.enumManifestFiles,
                    "valueObjectManifestFiles" to config.typeRegistry.valueObjectManifestFiles,
                ),
                "generators" to linkedMapOf(
                    "aggregate" to sanitizedGeneratorSnapshot(config.generators["aggregate"]),
                    "aggregateProjection" to sanitizedGeneratorSnapshot(config.generators["aggregate-projection"]),
                    "endpointRpc" to sanitizedGeneratorSnapshot(config.generators["endpoint-rpc"]),
                ),
                "artifactLayout" to config.artifactLayout,
                "templates" to linkedMapOf(
                    "preset" to config.templates.preset,
                    "overrideDirs" to config.templates.overrideDirs,
                    "conflictPolicy" to config.templates.conflictPolicy,
                ),
                "generatedSourceRoots" to generatedRoots,
            )
        )
}

private fun sanitizedDbSourceSnapshot(source: SourceConfig?): Map<String, Any?>? {
    if (source == null) {
        return null
    }
    val options = source.options
    val snapshot = linkedMapOf<String, Any?>()
    listOf("url", "username", "schema", "includeTables", "excludeTables").forEach { key ->
        if (options.containsKey(key)) {
            snapshot[key] = options[key]
        }
    }
    options["password"]?.toString()?.let { password ->
        snapshot["passwordHash"] = sha256Hex(password)
    }
    return snapshot
}

private fun sanitizedFileSourceSnapshot(source: SourceConfig?): Map<String, Any?>? {
    if (source == null) {
        return null
    }
    return linkedMapOf(
        "files" to source.options["files"].asStringList().sorted(),
    )
}

private fun sanitizedGeneratorSnapshot(generator: GeneratorConfig?): Map<String, Any?>? {
    if (generator == null) {
        return null
    }
    return linkedMapOf(
        "options" to generator.options.toSortedMap(),
    )
}

private fun sha256Hex(value: String): String =
    MessageDigest.getInstance("SHA-256")
        .digest(value.toByteArray(Charsets.UTF_8))
        .joinToString("") { byte -> "%02x".format(byte.toInt() and 0xff) }

internal fun generatedSourceTaskInputFiles(
    project: Project,
    config: ProjectConfig,
): FileCollection {
    val inputs = mutableListOf<Any>()
    config.sources["design-json"]?.options?.get("files").asStringList().mapTo(inputs) { project.file(it) }
    config.sources["design-json"]?.options?.get("manifestFile")?.toString()?.takeIf(String::isNotBlank)?.let { inputs += project.file(it) }
    config.typeRegistry.enumManifestFiles.mapTo(inputs) { project.file(it) }
    config.typeRegistry.valueObjectManifestFiles.mapTo(inputs) { project.file(it) }
    config.sources["value-object-manifest"]
        ?.options
        ?.get("files")
        .asStringList()
        .mapTo(inputs) { project.file(it) }
    config.typeRegistry.registryFile.takeIf { it.isNotBlank() }?.let { registryFile ->
        inputs += project.file(registryFile)
    }
    config.sources["db"]
        ?.options
        ?.get("url")
        ?.toString()
        ?.let { dbUrl -> inputs.addAll(dbRunScriptInputFiles(project, dbUrl)) }
    config.templates.overrideDirs
        .map { project.file(it) }
        .filter { it.exists() }
        .mapTo(inputs) { overrideDir -> project.fileTree(overrideDir) }
    return project.files(inputs)
}

internal fun generatedSourceTaskHasUntrackedLiveDbInput(project: Project, config: ProjectConfig): Boolean {
    val dbSource = config.sources["db"] ?: return false
    val dbUrl = dbSource.options["url"]?.toString().orEmpty()
    return dbRunScriptInputFiles(project, dbUrl).isEmpty()
}

internal fun dbRunScriptInputFiles(project: Project, dbUrl: String): List<File> {
    val runScriptPattern = Regex("""(?i)RUNSCRIPT\s+FROM\s+'([^']+)'""")
    return runScriptPattern.findAll(dbUrl)
        .map { match -> project.file(match.groupValues[1]) }
        .filter { file -> file.exists() }
        .toList()
}

private fun rebaseGeneratedSourcePlanItemForGradle(
    rootProject: Project,
    config: ProjectConfig,
    item: ArtifactPlanItem,
): ArtifactPlanItem {
    val rebased = GeneratedSourcePaths.rebaseGeneratedSourcePlanItem(rootProject.projectDir.toPath(), config, item)
    if (rebased.outputKind !in GENERATED_OUTPUT_KINDS) {
        return rebased
    }
    val (actualRoot, plannedRoot) = when (rebased.outputKind) {
        ArtifactOutputKind.GENERATED_SOURCE -> {
            val actual = generatedKotlinSourceDirectory(rootProject, config, item.moduleRole) ?: return rebased
            actual.toRootRelativeSlash(rootProject) to rebased.resolvedOutputRoot
        }

        ArtifactOutputKind.GENERATED_RESOURCE -> {
            val actual = generatedResourceDirectory(rootProject, config, item.moduleRole) ?: return rebased
            actual.toRootRelativeSlash(rootProject) to rebased.resolvedOutputRoot
        }

        else -> return rebased
    }
    val normalizedOutputPath = item.outputPath.toSlashPath()
    val suffix = if (normalizedOutputPath == plannedRoot || normalizedOutputPath.startsWith("$plannedRoot/")) {
        normalizedOutputPath.removePrefix(plannedRoot).trimStart('/')
    } else {
        return rebased.copy(resolvedOutputRoot = actualRoot)
    }
    val rebasedOutputPath = listOf(actualRoot, suffix)
        .filter { it.isNotBlank() }
        .joinToString("/")
    return rebased.copy(
        outputPath = rebasedOutputPath,
        resolvedOutputRoot = actualRoot,
    )
}

private fun File.toRootRelativeSlash(rootProject: Project): String {
    val rootPath = rootProject.projectDir.canonicalFile.toPath().normalize()
    val filePath = canonicalFile.toPath().normalize()
    require(filePath.startsWith(rootPath)) {
        "Generated source root must stay under the root project directory: $filePath"
    }
    return rootPath.relativize(filePath).toString().toSlashPath()
}

private fun String.toSlashPath(): String =
    replace('\\', '/').trim('/')

internal fun buildSourceRunner(
    project: Project,
    config: ProjectConfig,
    exportEnabled: Boolean,
    generatedSourcesOnly: Boolean = false,
): PipelineRunner = KeelRunnerAssembly.build(
    projectDir = project.projectDir.toPath(),
    config = config,
    extensionFiles = pipelineExtensionClasspath(project).files,
    exportEnabled = exportEnabled,
    generatedSourcesOnly = generatedSourcesOnly,
    analysis = false,
    outDir = project.projectDir.toPath(),
    transformPlanItem = { item -> rebaseGeneratedSourcePlanItemForGradle(project.rootProject, config, item) },
)

internal fun buildAnalysisRunner(project: Project, config: ProjectConfig, exportEnabled: Boolean): PipelineRunner =
    KeelRunnerAssembly.build(
        projectDir = project.projectDir.toPath(),
        config = config,
        extensionFiles = pipelineExtensionClasspath(project).files,
        exportEnabled = exportEnabled,
        generatedSourcesOnly = false,
        analysis = true,
        outDir = project.projectDir.toPath(),
        transformPlanItem = { item -> rebaseGeneratedSourcePlanItemForGradle(project.rootProject, config, item) },
    )

internal fun buildGeneratedSourceRunner(project: Project, config: ProjectConfig): PipelineRunner =
    buildSourceRunner(project, config, exportEnabled = true, generatedSourcesOnly = true)

internal fun buildRunner(project: Project, config: ProjectConfig, exportEnabled: Boolean): PipelineRunner =
    buildSourceRunner(project, config, exportEnabled)

internal fun builtInAuthoringSourceProviders(): List<SourceProvider> = KeelPipeline.authoringSourceProviders()

internal fun builtInAnalysisSourceProviders(): List<SourceProvider> = KeelPipeline.analysisSourceProviders()

internal fun builtInAuthoringGeneratorProviders(): List<GeneratorProvider> = KeelPipeline.authoringGeneratorProviders()

internal fun builtInAnalysisGeneratorProviders(): List<GeneratorProvider> = KeelPipeline.analysisGeneratorProviders()

internal fun builtInCapabilityDescriptors(): List<PipelineCapabilityDescriptor> = KeelPipeline.capabilityDescriptors()

internal fun loadPipelineExtensionRuntime(project: Project, config: ProjectConfig): PipelineExtensionRuntime {
    val configuration = project.configurations.findByName(KEEL_PIPELINE_CONFIGURATION_NAME)
        ?: return com.only4.keel.plugin.pipeline.core.emptyPipelineExtensionRuntime()
    return loadPipelineExtensionRuntime(
        files = configuration.files,
        parent = PipelinePlugin::class.java.classLoader,
        config = config,
    )
}
