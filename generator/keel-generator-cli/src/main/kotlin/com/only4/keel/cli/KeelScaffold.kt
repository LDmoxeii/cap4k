package com.only4.keel.cli

import com.only4.keel.plugin.pipeline.api.ArtifactPlanItem
import com.only4.keel.plugin.pipeline.api.ConflictPolicy
import com.only4.keel.plugin.pipeline.api.ProjectConfig
import com.only4.keel.plugin.pipeline.config.KeelConfigLoader
import com.only4.keel.plugin.pipeline.renderer.api.TemplateResolver
import com.only4.keel.plugin.pipeline.renderer.pebble.PebbleArtifactRenderer
import java.io.IOException
import java.io.PrintStream
import java.net.JarURLConnection
import java.nio.file.Files
import java.nio.file.InvalidPathException
import java.nio.file.Path
import java.nio.file.StandardOpenOption.CREATE_NEW
import java.nio.file.StandardOpenOption.WRITE
import java.nio.file.attribute.PosixFileAttributeView
import java.nio.file.attribute.PosixFilePermission
import java.util.Locale

private const val ARCHETYPE = "archetypes/minimal"
private val kebab = Regex("[a-z][a-z0-9]*(?:-[a-z0-9]+)*")
private val packageSegment = Regex("[a-z][a-z0-9_]*")
private val kotlinKeywords = setOf(
    "as", "break", "class", "continue", "do", "else", "false", "for", "fun", "if", "in", "interface", "is",
    "null", "object", "package", "return", "super", "this", "throw", "true", "try", "typealias", "typeof",
    "val", "var", "when", "while",
)

internal fun scaffold(arguments: List<String>, out: PrintStream): Int {
    val options = mutableMapOf<String, String>()
    var i = 0
    while (i < arguments.size) {
        val option = arguments[i++]
        if (option !in setOf("--project", "--group", "--artifact", "--package", "--name")) {
            throw KeelUsageException("unknown argument: $option")
        }
        val value = arguments.getOrNull(i++)?.takeUnless { it.startsWith("--") }
            ?: throw KeelUsageException("$option 缺少参数值")
        if (options.putIfAbsent(option, value) != null) {
            throw KeelUsageException("$option 重复指定")
        }
    }

    val target = options["--project"] ?: throw KeelUsageException("new 缺少 --project <dir>")
    val projectDir = try {
        Path.of(target).toAbsolutePath().normalize()
    } catch (failure: InvalidPathException) {
        throw KeelUsageException("$target: ${failure.reason}")
    }
    fun invalid(message: String): Nothing = throw KeelUsageException("$projectDir: $message")
    val directoryName = projectDir.fileName?.toString().orEmpty().lowercase(Locale.ROOT)
        .replace(Regex("[^a-z0-9]+"), "-").trim('-')
    val artifact = options["--artifact"] ?: directoryName
    if (!kebab.matches(artifact)) invalid("--artifact 必须为小写 kebab-case；实际 $artifact")
    val defaultPackage = artifact.replace('-', '_').let { if (it in kotlinKeywords) "${it}_app" else it }
    val group = options["--group"] ?: "com.$defaultPackage"
    if (group.split('.').any { !kebab.matches(it) && !packageSegment.matches(it) }) {
        invalid("--group 必须为小写、点分的 Maven group；实际 $group")
    }
    val basePackage = options["--package"] ?: group.split('.').joinToString(".") { segment ->
        segment.replace('-', '_').let { if (it in kotlinKeywords) "${it}_app" else it }
    }
    if (basePackage.split('.').any { !packageSegment.matches(it) || it in kotlinKeywords }) {
        invalid("--package 必须为小写、点分的 Kotlin 包名；实际 $basePackage")
    }
    val name = options["--name"] ?: artifact
    if (name.isBlank() || name.any(Char::isISOControl)) {
        invalid("--name 不能为空或含控制字符")
    }

    fun <T> filesystem(step: String, action: () -> T): T = try {
        action()
    } catch (failure: IOException) {
        invalid("$step 失败：${failure.message}")
    }

    filesystem("检查目标目录") {
        if (Files.exists(projectDir)) {
            if (!Files.isDirectory(projectDir)) invalid("目标不是目录")
            Files.newDirectoryStream(projectDir).use { children ->
                if (children.iterator().hasNext()) invalid("目标目录非空，不会覆盖现有文件")
            }
        }
    }
    val appClass = artifact.split('-').joinToString("") { it.replaceFirstChar(Char::uppercaseChar) } + "Application"
    val context = mapOf(
        "group" to group,
        "artifact" to artifact,
        "basePackage" to basePackage,
        "appClass" to appClass,
        "yamlName" to name.replace("\\", "\\\\").replace("\"", "\\\""),
    )
    val resources = minimalArchetype()
    val plans = resources.filter { it.endsWith(".template") }.map { resource ->
        ArtifactPlanItem(
            generatorId = "new",
            moduleRole = "project",
            templateId = resource,
            outputPath = resource.removeSuffix(".template")
                .replace("__PACKAGE_PATH__", basePackage.replace('.', '/'))
                .replace("__APP_CLASS_NAME__", appClass),
            context = context,
            conflictPolicy = ConflictPolicy.FAIL,
        )
    }
    val renderer = PebbleArtifactRenderer(object : TemplateResolver {
        override fun resolve(templateId: String): String =
            openArchetypeResource(templateId).bufferedReader(Charsets.UTF_8).use { it.readText() }
    })
    val rendered = renderer.render(plans, ProjectConfig())
    val (configFile, otherFiles) = rendered.partition { it.outputPath == KeelConfigLoader.FILE_NAME }
    val config = configFile.single()
    KeelConfigLoader.parse(projectDir, config.content)

    filesystem("创建目标目录") { Files.createDirectories(projectDir) }
    for (file in otherFiles) {
        filesystem("写入 ${file.outputPath}") {
            val path = projectDir.resolve(file.outputPath)
            Files.createDirectories(path.parent)
            Files.writeString(path, file.content, CREATE_NEW, WRITE)
        }
    }
    for (resource in resources.filterNot { it.endsWith(".template") }) {
        filesystem("写入 $resource") {
            val path = projectDir.resolve(resource)
            Files.createDirectories(path.parent)
            openArchetypeResource(resource).use { Files.copy(it, path) }
            if (resource == "gradlew" && Files.getFileAttributeView(path, PosixFileAttributeView::class.java) != null) {
                Files.setPosixFilePermissions(path, Files.getPosixFilePermissions(path) + PosixFilePermission.OWNER_EXECUTE)
            }
        }
    }
    filesystem("写入 ${config.outputPath}") {
        val staging = Files.createTempFile(projectDir, ".keel-", ".tmp")
        try {
            Files.writeString(staging, config.content)
            Files.move(staging, projectDir.resolve(config.outputPath))
        } finally {
            Files.deleteIfExists(staging)
        }
    }
    out.println("created $artifact in $projectDir")
    return EXIT_SUCCESS
}

private fun openArchetypeResource(resource: String) =
    checkNotNull(KeelArchetype::class.java.getResourceAsStream("/$ARCHETYPE/$resource")) {
        "缺少发行版 archetype 文件 $resource"
    }

private fun minimalArchetype(): List<String> {
    val url = checkNotNull(KeelArchetype::class.java.getResource("/$ARCHETYPE")) { "缺少发行版 archetype $ARCHETYPE" }
    val resources = when (url.protocol) {
        "jar" -> {
            val connection = url.openConnection() as JarURLConnection
            connection.useCaches = false
            connection.jarFile.use { jar ->
                jar.entries().asSequence()
                    .filter { !it.isDirectory && it.name.startsWith("$ARCHETYPE/") }
                    .map { it.name.removePrefix("$ARCHETYPE/") }.toList()
            }
        }
        "file" -> {
            val root = Path.of(url.toURI())
            Files.walk(root).use { files ->
                files.filter { Files.isRegularFile(it) }.map { root.relativize(it).joinToString("/") }.toList()
            }
        }
        else -> error("不支持的 archetype 资源位置：$url")
    }
    return resources.sorted()
}

private object KeelArchetype
