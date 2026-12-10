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
        val first = renderTo(tempDir.resolve("first"))
        val second = renderTo(tempDir.resolve("second"))

        assertEquals(
            relativePaths(tempDir.resolve("first"), first.writtenPaths),
            relativePaths(tempDir.resolve("second"), second.writtenPaths),
        )
        assertEquals(
            TreeHash.sha256(tempDir.resolve("first"), first.writtenPaths),
            TreeHash.sha256(tempDir.resolve("second"), second.writtenPaths),
        )
        assertEquals(3, first.writtenPaths.size)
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
