package com.only4.keel.cli

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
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

        val expected = CliTestSupport.parityFixture.resolve("expected-tree.sha256").readText().trim()

        // 哈希取自 CLI 自己写出的目录，避免“渲染器算对、CLI 写错”时测试仍然通过。
        assertEquals(3, CliTestSupport.fileCount(out))
        assertEquals(expected, CliTestSupport.treeHash(out))
    }
}
