package com.only4.keel.plugin.pipeline.gradle

import org.gradle.testkit.runner.BuildResult
import org.gradle.testkit.runner.GradleRunner
import java.nio.file.Files
import java.nio.file.Path
import kotlin.io.path.ExperimentalPathApi
import kotlin.io.path.copyToRecursively
import kotlin.io.path.readText
import kotlin.io.path.writeText

object FunctionalFixtureSupport {

    private const val FUNCTIONAL_REPO_PLACEHOLDER = "__CAP4K_FUNCTIONAL_REPO__"
    private const val FUNCTIONAL_ALIAS_REPO_PLACEHOLDER = "__CAP4K_FUNCTIONAL_ALIAS_REPO__"
    private const val PROJECT_DIR_PLACEHOLDER = "__PROJECT_DIR__"
    private const val MEM_DB_PLACEHOLDER = "__MEM_DB__"

    @OptIn(ExperimentalPathApi::class)
    fun copyFixture(targetDir: Path, fixtureName: String = "design-sample") {
        val sourceDir = Path.of(
            requireNotNull(FunctionalFixtureSupport::class.java.getResource("/functional/$fixtureName")) {
                "Missing functional fixture directory: $fixtureName"
            }.toURI()
        )
        sourceDir.copyToRecursively(targetDir, followLinks = false)
        rewriteFunctionalRepoPlaceholder(targetDir)
        rewriteProjectPlaceholders(targetDir)
    }

    fun copyCompileFixture(targetDir: Path, fixtureName: String) {
        copyFixture(targetDir, fixtureName)
    }

    fun functionalRepoRoot(): Path = repositoryRoot().resolve("build").resolve("functional-repo")

    private fun rewriteFunctionalRepoPlaceholder(projectDir: Path) {
        val repoPath = functionalRepoRoot().toString().replace("\\", "/")
        Files.walk(projectDir).use { paths ->
            paths.filter { Files.isRegularFile(it) && it.isRewritableFixtureFile() }
                .forEach { file ->
                    val content = file.readText()
                    if (content.contains(FUNCTIONAL_REPO_PLACEHOLDER)) {
                        file.writeText(content.replace(FUNCTIONAL_REPO_PLACEHOLDER, repoPath))
                    }
                }
        }
    }

    private fun rewriteProjectPlaceholders(projectDir: Path) {
        val absoluteProjectDir = projectDir.toAbsolutePath().normalize().toString().replace("\\", "/")
        val databaseName = "cap4k_roundtrip_" + projectDir.toAbsolutePath().toString().hashCode().toUInt().toString(16)
        Files.walk(projectDir).use { paths ->
            paths.filter { Files.isRegularFile(it) && it.isRewritableFixtureFile() }
                .forEach { file ->
                    val content = file.readText()
                    val rewritten = content
                        .replace(PROJECT_DIR_PLACEHOLDER, absoluteProjectDir)
                        .replace(MEM_DB_PLACEHOLDER, databaseName)
                    if (rewritten != content) {
                        file.writeText(rewritten)
                    }
                }
        }
    }

    private fun Path.isRewritableFixtureFile(): Boolean =
        fileName.toString().endsWith(".kts") || fileName.toString() == "keel.yaml"

    fun runner(projectDir: Path, vararg arguments: String): GradleRunner = GradleRunner.create()
        .withProjectDir(projectDir.toFile())
        .withPluginClasspath()
        .withTestKitDir(gradleUserHome().toFile())
        .withArguments(*arguments)

    fun repositoryRoot(): Path = discoverRepositoryRoot()

    private fun gradleUserHome(): Path {
        val configured = System.getenv("GRADLE_USER_HOME")
        return if (configured.isNullOrBlank()) {
            Path.of(System.getProperty("user.home"), ".gradle")
        } else {
            Path.of(configured)
        }
    }

    fun generateThenCompile(projectDir: Path, vararg compileTasks: String): Pair<BuildResult, BuildResult> {
        require(compileTasks.isNotEmpty()) {
            "compileTasks must not be empty"
        }
        val generateResult = runner(projectDir, "keelGenerate").build()
        val compileResult = runner(projectDir, *compileTasks).build()
        return generateResult to compileResult
    }

    private fun discoverRepositoryRoot(): Path {
        val startPoints = linkedSetOf<Path>()
        val userDir = System.getProperty("user.dir")
        if (!userDir.isNullOrBlank()) {
            startPoints.add(Path.of(userDir).toAbsolutePath().normalize())
        }
        resolveClassLocationStartPoint()?.let { startPoints.add(it) }

        for (start in startPoints) {
            searchUpwardForRepositoryRoot(start)?.let { return it }
        }

        throw IllegalStateException(
            "Unable to locate cap4k repository root from start points: ${
                startPoints.joinToString { it.toString() }
            }"
        )
    }

    private fun resolveClassLocationStartPoint(): Path? = runCatching {
        val location = FunctionalFixtureSupport::class.java.protectionDomain.codeSource.location
        val path = Path.of(location.toURI()).toAbsolutePath().normalize()
        if (Files.isRegularFile(path)) path.parent else path
    }.getOrNull()

    private fun searchUpwardForRepositoryRoot(start: Path): Path? {
        var cursor = start
        while (true) {
            if (isRepositoryRoot(cursor)) {
                return cursor
            }
            cursor = cursor.parent ?: return null
        }
    }

    private fun isRepositoryRoot(dir: Path): Boolean = Files.exists(dir.resolve("settings.gradle.kts")) &&
        Files.isDirectory(dir.resolve("runtime/keel-runtime-core")) &&
        Files.isDirectory(dir.resolve("generator/keel-generator-gradle-plugin"))
}
