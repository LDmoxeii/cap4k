package com.only4.keel.plugin.pipeline.gradle

import com.only4.keel.plugin.pipeline.config.KeelConfigLoader
import com.only4.keel.plugin.pipeline.core.KeelRenderer
import com.only4.keel.plugin.pipeline.core.testing.TreeHash
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Path
import kotlin.io.path.ExperimentalPathApi
import kotlin.io.path.copyToRecursively
import kotlin.io.path.readText
import kotlin.io.path.writeText

/**
 * A4 / A13：Gradle `keelGenerate` 与 CLI 共用同一渲染入口，产物树哈希必须逐字节一致。
 */
class KeelGenerateParityTest {

    @OptIn(ExperimentalPathApi::class)
    @Test
    fun keelGenerateMatchesExpectedTree(@TempDir tempDir: Path) {
        val projectDir = copyParityFixture(tempDir)

        val result = FunctionalFixtureSupport.runner(projectDir, "keelGenerate").build()

        assertEquals(org.gradle.testkit.runner.TaskOutcome.SUCCESS, result.task(":keelGenerate")?.outcome)
        val expected = projectDir.resolve("expected-tree.sha256").readText().trim()
        assertEquals(expected, treeHash(projectDir))
    }

    @OptIn(ExperimentalPathApi::class)
    @Test
    fun keelGenerateMatchesOverrideTree(@TempDir tempDir: Path) {
        val projectDir = copyParityFixture(tempDir)
        enableTemplateOverride(projectDir)

        val result = FunctionalFixtureSupport.runner(projectDir, "keelGenerate").build()

        assertEquals(org.gradle.testkit.runner.TaskOutcome.SUCCESS, result.task(":keelGenerate")?.outcome)
        val expected = projectDir.resolve("expected-tree.override.sha256").readText().trim()
        val baseline = projectDir.resolve("expected-tree.sha256").readText().trim()
        val actual = treeHash(projectDir)
        assertEquals(expected, actual)
        assertNotEquals(baseline, actual)
    }

    private fun treeHash(projectDir: Path): String {
        val config = KeelConfigLoader.load(projectDir).config
        val scratch = projectDir.resolveSibling("scratch-${System.nanoTime()}")
        val writtenPaths = KeelRenderer(projectDir).render(config, emptyList(), scratch).writtenPaths
        val relativePaths = writtenPaths.map { written ->
            scratch.relativize(java.nio.file.Path.of(written)).toString().replace('\\', '/')
        }
        return TreeHash.sha256(projectDir, relativePaths)
    }

    @OptIn(ExperimentalPathApi::class)
    private fun copyParityFixture(tempDir: Path): Path {
        val fixture = FunctionalFixtureSupport.repositoryRoot().resolve("generator/examples/parity")
        val target = tempDir.resolve("parity")
        fixture.copyToRecursively(target, followLinks = false, overwrite = true)
        return target
    }

    private fun enableTemplateOverride(projectDir: Path) {
        val configFile = projectDir.resolve("keel.yaml")
        configFile.writeText(
            configFile.readText().replace(
                "  conflictPolicy: skip",
                "  overrideDirs: [codegen/templates]\n  conflictPolicy: skip",
            )
        )
    }
}
