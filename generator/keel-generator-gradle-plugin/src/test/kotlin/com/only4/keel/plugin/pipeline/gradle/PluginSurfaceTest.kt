package com.only4.keel.plugin.pipeline.gradle

import com.only4.keel.plugin.pipeline.api.PipelinePublicTasks
import org.gradle.testfixtures.ProjectBuilder
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.nio.file.Files
import kotlin.io.path.writeText

class PluginSurfaceTest {

    @Test
    fun `noDslExtensionIsRegistered`() {
        val project = ProjectBuilder.builder().build()

        project.pluginManager.apply(PipelinePlugin::class.java)

        assertNull(project.extensions.findByName("cap4k"))

        // 真实构建脚本：旧 `cap4k { }` DSL 必须直接失败，不保留兼容层。
        val projectDir = Files.createTempDirectory("keel-plugin-surface-dsl")
        projectDir.resolve("settings.gradle.kts").writeText("""rootProject.name = "keel-plugin-surface-dsl"""")
        projectDir.resolve("build.gradle.kts").writeText(
            """
            plugins {
                id("io.github.ldmoxeii.keel.pipeline")
            }

            cap4k {
            }
            """.trimIndent()
        )

        val result = FunctionalFixtureSupport.runner(projectDir, "help").buildAndFail()

        assertTrue(
            result.output.contains("cap4k"),
            "expected the unresolved cap4k DSL to be reported, output:\n${result.output}",
        )
    }

    @Test
    fun `tasksAreNamedKeel`() {
        val project = ProjectBuilder.builder().build()

        project.pluginManager.apply(PipelinePlugin::class.java)

        val keelTasks = project.tasks.filter { task -> task.name.startsWith("keel") }

        assertEquals(PipelinePublicTasks.all.sorted(), keelTasks.map { it.name }.sorted())
        assertTrue(keelTasks.all { it.group == "keel" })
        assertTrue(project.tasks.none { it.name.startsWith("cap4k") })
    }
}
