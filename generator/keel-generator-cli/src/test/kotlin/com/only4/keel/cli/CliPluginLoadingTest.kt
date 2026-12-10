package com.only4.keel.cli

import com.only4.keel.plugin.pipeline.api.ArtifactAddonContext
import com.only4.keel.plugin.pipeline.api.ArtifactAddonProvider
import com.only4.keel.plugin.pipeline.api.ArtifactPlanItem
import com.only4.keel.plugin.pipeline.api.PIPELINE_EXTENSION_SPI_VERSION
import com.only4.keel.plugin.pipeline.api.PipelineContribution
import com.only4.keel.plugin.pipeline.api.PipelineExtensionDescriptor
import com.only4.keel.plugin.pipeline.api.PipelineExtensionProvider
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Path

class CliPluginLoadingTest {

    @Test
    fun loadsPluginJars(@TempDir tempDir: Path) {
        val jar = tempDir.resolve("plugin.jar")
        CliTestSupport.createPluginJar(jar, SinglePluginProvider::class.java.name)
        val out = tempDir.resolve("out")

        val cli = CliTestSupport.run(
            "render",
            "--project", CliTestSupport.parityFixture.toString(),
            "--out", out.toString(),
            "--plugin", jar.toString(),
        )

        assertEquals(0, cli.exit, cli.stderr)
        assertEquals("", cli.stderr)
    }

    @Test
    fun duplicatePluginIdFails(@TempDir tempDir: Path) {
        val jar = tempDir.resolve("duplicate-plugin.jar")
        CliTestSupport.createPluginJar(
            jar,
            SinglePluginProvider::class.java.name,
            DuplicatePluginProvider::class.java.name,
        )
        val out = tempDir.resolve("out")

        val cli = CliTestSupport.run(
            "render",
            "--project", CliTestSupport.parityFixture.toString(),
            "--out", out.toString(),
            "--plugin", jar.toString(),
        )

        assertEquals(2, cli.exit)
        assertEquals("", cli.stdout)
        assertTrue(cli.stderr.contains("duplicate pipeline extension id: cli-test-plugin"))
    }

    abstract class BasePluginProvider : PipelineExtensionProvider {
        override val descriptor: PipelineExtensionDescriptor = PipelineExtensionDescriptor(
            id = "cli-test-plugin",
            displayName = "CLI Test Plugin",
            spiVersion = PIPELINE_EXTENSION_SPI_VERSION,
        )

        override val contributions: List<PipelineContribution> = listOf(
            object : ArtifactAddonProvider {
                override val id: String = this@BasePluginProvider.javaClass.simpleName + "-addon"

                override fun plan(context: ArtifactAddonContext): List<ArtifactPlanItem> = emptyList()
            }
        )
    }

    class SinglePluginProvider : BasePluginProvider()

    class DuplicatePluginProvider : BasePluginProvider()
}
