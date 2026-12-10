package com.only4.keel.cli

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Files
import java.nio.file.Path

class CliModelErrorTest {

    @Test
    fun modelErrorExitsWithTwo(@TempDir projectDir: Path) {
        Files.writeString(
            projectDir.resolve("keel.yaml"),
            """
            project:
              basePackage: com.acme.dup
              layout: single-module
            model:
              dir: model
              include: ["*.model.yaml"]
            """.trimIndent() + "\n",
        )
        val modelDir = Files.createDirectories(projectDir.resolve("model"))
        val duplicateSlice = """
            contexts:
              shared:
                description: duplicated context
            """.trimIndent() + "\n"
        Files.writeString(modelDir.resolve("first.model.yaml"), duplicateSlice)
        Files.writeString(modelDir.resolve("second.model.yaml"), duplicateSlice)

        val cli = CliTestSupport.run(
            "render",
            "--project", projectDir.toString(),
            "--out", projectDir.resolve("out").toString(),
        )

        assertEquals(2, cli.exit)
        assertEquals("", cli.stdout)
        assertTrue(cli.stderr.contains(".model.yaml"))
        assertTrue(cli.stderr.contains("contexts.shared"))
        assertTrue(cli.stderr.contains("DUPLICATE") || cli.stderr.contains("重复定义"))
    }

    @Test
    fun unknownModelKeyExitsWithTwo(@TempDir projectDir: Path) {
        Files.writeString(
            projectDir.resolve("keel.yaml"),
            """
            project:
              basePackage: com.acme.dup
              layout: single-module
            model:
              dir: model
              include: ["*.model.yaml"]
              typoKey: x
            """.trimIndent() + "\n",
        )
        Files.createDirectories(projectDir.resolve("model"))

        val cli = CliTestSupport.run(
            "render",
            "--project", projectDir.toString(),
            "--out", projectDir.resolve("out").toString(),
        )

        assertEquals(2, cli.exit)
        assertEquals("", cli.stdout)
        assertTrue(cli.stderr.contains("[keel.yaml] model.typoKey"), cli.stderr)
    }
}
