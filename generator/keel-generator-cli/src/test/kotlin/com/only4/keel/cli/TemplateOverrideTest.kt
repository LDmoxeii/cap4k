package com.only4.keel.cli

import com.only4.keel.plugin.pipeline.config.KeelConfigLoader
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

        val overrideHash = CliTestSupport.parityFixture.resolve("expected-tree.override.sha256")
            .toFile()
            .readText()
            .trim()
        val baseHash = CliTestSupport.parityFixture.resolve("expected-tree.sha256").toFile().readText().trim()
        // A13 的 CLI 侧直接对 CLI 写出的目录取哈希，与 Gradle keelGenerate 侧各自独立命中同一期望值。
        val actualHash = CliTestSupport.treeHash(out)

        assertEquals(overrideHash, actualHash)
        assertNotEquals(baseHash, actualHash)
        val overridden = out.resolve("src/main/kotlin/com/example/parity/application/commands/order/submit/SubmitOrderCmd.kt")
        assertEquals(true, Files.readString(overridden).contains("// parity override marker"))
    }
}
