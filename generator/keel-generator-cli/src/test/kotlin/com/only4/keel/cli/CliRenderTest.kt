package com.only4.keel.cli

import com.only4.keel.plugin.pipeline.config.KeelConfigLoader
import com.only4.keel.plugin.pipeline.core.KeelRenderer
import com.only4.keel.plugin.pipeline.core.testing.TreeHash
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Files
import java.nio.file.Path
import kotlin.io.path.readText

class CliRenderTest {

    @Test
    fun rendersFixtureToExpectedTree(@TempDir tempDir: Path) {
        val out = tempDir.resolve("out")
        val cli = CliTestSupport.run(
            "render",
            "--project", CliTestSupport.parityFixture.toString(),
            "--out", out.toString(),
        )

        assertEquals(0, cli.exit, cli.stderr)
        assertEquals("", cli.stderr)

        val pathsDir = tempDir.resolve("out-for-paths")
        val writtenPaths = renderFixture(pathsDir)
        val expected = CliTestSupport.parityFixture.resolve("expected-tree.sha256").readText().trim()
        assertEquals(expected, TreeHash.sha256(pathsDir, writtenPaths))
        assertEquals(3, writtenPaths.size)
        assertEquals(3, Files.walk(out).use { paths -> paths.filter(Files::isRegularFile).count() }.toInt())
    }

    @Test
    fun rendersSingleModuleFixtureFromAnUnrelatedWorkingDirectory(@TempDir tempDir: Path) {
        val out = tempDir.resolve("out")

        val cli = CliTestSupport.run(
            "render",
            "--project", CliTestSupport.parityFixture.toString(),
            "--out", out.toString(),
        )

        assertEquals(0, cli.exit, cli.stderr)
        Files.walk(out).use { paths ->
            val files = paths.filter(Files::isRegularFile).map { it.toString() }.toList()
            assertEquals(3, files.size)
        }
    }

    private fun renderFixture(outDir: Path): List<String> {
        val loaded = KeelConfigLoader.load(CliTestSupport.parityFixture)
        val result = KeelRenderer(CliTestSupport.parityFixture).render(loaded.config, emptyList(), outDir)
        return result.writtenPaths
    }
}
