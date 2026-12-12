package com.only4.keel.cli

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Files
import java.nio.file.Path

class CliExitCodeTest {

    @Test
    fun successWritesSummaryOnly(@TempDir tempDir: Path) {
        val cli = CliTestSupport.run(
            "render",
            "--project", CliTestSupport.parityFixture.toString(),
            "--out", tempDir.resolve("out").toString(),
        )

        assertEquals(0, cli.exit)
        assertEquals("", cli.stderr)
        val lines = cli.stdout.trim().lines()
        assertEquals(1, lines.size)
        assertTrue(lines.single().startsWith("rendered 3 artifacts into "))
    }

    @Test
    fun internalErrorExitsOne(@TempDir projectDir: Path) {
        CliTestSupport.copyParityFixture(projectDir)
        CliTestSupport.enableTemplateOverride(projectDir)
        val template = projectDir.resolve("codegen/templates/design/command.kt.peb")
        Files.writeString(template, "{% if %}")

        val cli = CliTestSupport.run(
            "render",
            "--project", projectDir.toString(),
            "--out", projectDir.resolve("out").toString(),
        )

        assertEquals(1, cli.exit)
        assertEquals("", cli.stdout)
        assertTrue(cli.stderr.contains("keel: internal error"))
        assertFalse(cli.stderr.contains("rendered "))
    }

    @Test
    fun missingProjectArgumentExitsWithTwo(@TempDir tempDir: Path) {
        val cli = CliTestSupport.run("render", "--out", tempDir.resolve("out").toString())

        assertEquals(2, cli.exit)
        assertEquals("", cli.stdout)
        assertTrue(cli.stderr.contains("--project"))
    }

    @Test
    fun classesDirectoryRequiresThePackagedDistributionForVersion() {
        val cli = CliTestSupport.run("--version")

        assertEquals(EXIT_PRECONDITION, cli.exit)
        assertEquals("", cli.stdout)
        assertTrue(cli.stderr.contains("发行版"))
        assertTrue(cli.stderr.contains("期望版本"))
    }
}
