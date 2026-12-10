package com.only4.keel.cli

import com.only4.keel.plugin.pipeline.config.KeelConfigLoader
import com.only4.keel.plugin.pipeline.core.KeelRenderer
import com.only4.keel.plugin.pipeline.core.testing.TreeHash
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Files
import java.nio.file.Path

class TemplateOverrideTest {

    @Test
    fun overrideDirsResolveAgainstProject(@TempDir projectDir: Path) {
        CliTestSupport.copyParityFixture(projectDir)
        CliTestSupport.enableTemplateOverride(projectDir)

        val config = KeelConfigLoader.load(projectDir).config

        assertEquals(
            listOf(projectDir.toAbsolutePath().normalize().resolve("codegen/templates").toString()),
            config.templates.overrideDirs,
        )
    }

    @Test
    fun cliRendersOverrideTree(@TempDir tempDir: Path) {
        val projectDir = CliTestSupport.copyParityFixture(tempDir.resolve("project"))
        CliTestSupport.enableTemplateOverride(projectDir)
        val out = tempDir.resolve("out")

        val cli = CliTestSupport.run(
            "render",
            "--project", projectDir.toString(),
            "--out", out.toString(),
        )
        assertEquals(0, cli.exit, cli.stderr)

        val loaded = KeelConfigLoader.load(projectDir)
        val pathsDir = tempDir.resolve("out-for-paths")
        val writtenPaths = KeelRenderer(projectDir).render(loaded.config, emptyList(), pathsDir).writtenPaths
        val overrideHash = CliTestSupport.parityFixture.resolve("expected-tree.override.sha256")
            .toFile()
            .readText()
            .trim()
        val baseHash = CliTestSupport.parityFixture.resolve("expected-tree.sha256").toFile().readText().trim()

        assertEquals(overrideHash, TreeHash.sha256(pathsDir, writtenPaths))
        assertNotEquals(baseHash, overrideHash)
        val overridden = out.resolve("src/main/kotlin/com/example/parity/application/commands/order/submit/SubmitOrderCmd.kt")
        assertEquals(true, Files.readString(overridden).contains("// parity override marker"))
    }
}
