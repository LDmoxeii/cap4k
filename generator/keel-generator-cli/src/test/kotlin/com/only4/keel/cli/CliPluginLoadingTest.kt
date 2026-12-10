package com.only4.keel.cli

import com.only4.keel.plugin.pipeline.api.ArtifactAddonContext
import com.only4.keel.plugin.pipeline.api.ArtifactAddonProvider
import com.only4.keel.plugin.pipeline.api.ArtifactPlanItem
import com.only4.keel.plugin.pipeline.api.ConflictPolicy
import com.only4.keel.plugin.pipeline.api.PIPELINE_EXTENSION_SPI_VERSION
import com.only4.keel.plugin.pipeline.api.PipelineContribution
import com.only4.keel.plugin.pipeline.api.PipelineExtensionDescriptor
import com.only4.keel.plugin.pipeline.api.PipelineExtensionProvider
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Files
import java.nio.file.Path

class CliPluginLoadingTest {

    @Test
    fun loadsPluginJarsAndRendersPluginArtifacts(@TempDir tempDir: Path) {
        val projectDir = CliTestSupport.copyParityFixture(tempDir.resolve("project"))
        CliTestSupport.enableTemplateOverride(projectDir)
        val addonTemplate = projectDir.resolve(
            "codegen/templates/addons/${BasePluginProvider.ADDON_ID}/plugin-marker.peb",
        )
        Files.createDirectories(addonTemplate.parent)
        Files.writeString(addonTemplate, "plugin marker\n")

        val jar = tempDir.resolve("plugin.jar")
        CliTestSupport.createPluginJar(jar, SinglePluginProvider::class.java.name)

        val baselineOut = tempDir.resolve("baseline")
        val baseline = CliTestSupport.run(
            "render",
            "--project", projectDir.toString(),
            "--out", baselineOut.toString(),
        )
        assertEquals(0, baseline.exit, baseline.stderr)
        assertEquals(false, Files.exists(baselineOut.resolve("plugin-marker.txt")))

        val out = tempDir.resolve("out")
        val cli = CliTestSupport.run(
            "render",
            "--project", projectDir.toString(),
            "--out", out.toString(),
            "--plugin", jar.toString(),
        )

        assertEquals(0, cli.exit, cli.stderr)
        assertEquals("", cli.stderr)
        // "生效"= 插件计划项真的参与了渲染并落盘，而不是只被 ServiceLoader 读到。
        assertEquals("plugin marker", Files.readString(out.resolve("plugin-marker.txt")).trim())
        assertEquals(CliTestSupport.fileCount(baselineOut) + 1, CliTestSupport.fileCount(out))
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
        companion object {
            const val ADDON_ID = "SinglePluginProvider-addon"
        }

        override val descriptor: PipelineExtensionDescriptor = PipelineExtensionDescriptor(
            id = "cli-test-plugin",
            displayName = "CLI Test Plugin",
            spiVersion = PIPELINE_EXTENSION_SPI_VERSION,
        )

        override val contributions: List<PipelineContribution> = listOf(
            object : ArtifactAddonProvider {
                override val id: String = this@BasePluginProvider.javaClass.simpleName + "-addon"

                override fun plan(context: ArtifactAddonContext): List<ArtifactPlanItem> = listOf(
                    ArtifactPlanItem(
                        generatorId = "cli-test-plugin",
                        moduleRole = "project",
                        templateId = "addons/${ADDON_ID}/plugin-marker.peb",
                        outputPath = "plugin-marker.txt",
                        conflictPolicy = ConflictPolicy.SKIP,
                    ),
                )
            }
        )
    }

    class SinglePluginProvider : BasePluginProvider()

    class DuplicatePluginProvider : BasePluginProvider()
}
