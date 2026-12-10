package com.only4.keel.cli

import com.only4.keel.plugin.pipeline.config.KeelConfigLoader
import com.only4.keel.plugin.pipeline.core.KeelRenderer
import com.only4.keel.plugin.pipeline.core.testing.TreeHash
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Path

class CliDeterminismTest {

    @Test
    fun secondRenderProducesIdenticalTree(@TempDir tempDir: Path) {
        val firstOut = tempDir.resolve("first")
        val secondOut = tempDir.resolve("second")
        val first = CliTestSupport.run(
            "render",
            "--project", CliTestSupport.parityFixture.toString(),
            "--out", firstOut.toString(),
        )
        val second = CliTestSupport.run(
            "render",
            "--project", CliTestSupport.parityFixture.toString(),
            "--out", secondOut.toString(),
        )

        assertEquals(0, first.exit, first.stderr)
        assertEquals(0, second.exit, second.stderr)
        assertEquals(3, CliTestSupport.fileCount(firstOut))
        assertEquals(CliTestSupport.treeHash(firstOut), CliTestSupport.treeHash(secondOut))

        // writtenPaths 的集合与顺序由渲染结果给出，CLI 只打印条数，所以这一项直接看共享渲染入口。
        val firstPaths = renderTo(tempDir.resolve("paths-first"))
        val secondPaths = renderTo(tempDir.resolve("paths-second"))

        assertEquals(
            relativePaths(tempDir.resolve("paths-first"), firstPaths.writtenPaths),
            relativePaths(tempDir.resolve("paths-second"), secondPaths.writtenPaths),
        )
        assertEquals(
            TreeHash.sha256(tempDir.resolve("paths-first"), firstPaths.writtenPaths),
            TreeHash.sha256(tempDir.resolve("paths-second"), secondPaths.writtenPaths),
        )
        assertEquals(3, firstPaths.writtenPaths.size)
    }

    private fun relativePaths(root: Path, writtenPaths: List<String>): List<String> {
        val normalizedRoot = root.toAbsolutePath().normalize()
        return writtenPaths.map { writtenPath ->
            normalizedRoot.relativize(Path.of(writtenPath).normalize()).toString().replace('\\', '/')
        }
    }

    private fun renderTo(outDir: Path): com.only4.keel.plugin.pipeline.api.PipelineResult {
        val loaded = KeelConfigLoader.load(CliTestSupport.parityFixture)
        return KeelRenderer(CliTestSupport.parityFixture).render(loaded.config, emptyList(), outDir)
    }
}
