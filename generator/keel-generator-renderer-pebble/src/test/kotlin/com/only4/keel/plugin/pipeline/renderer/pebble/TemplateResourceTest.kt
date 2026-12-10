package com.only4.keel.plugin.pipeline.renderer.pebble

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.net.URLClassLoader
import java.nio.file.Files
import kotlin.io.path.createDirectories
import kotlin.io.path.writeText

class TemplateResourceTest {

    @Test
    fun templatesLiveUnderKeelPrefix() {
        val addonRoot = Files.createTempDirectory("keel-addon-resource")
        val templateId = "addons/sample-addon/sample.kt.peb"
        addonRoot.resolve("keel/$templateId").parent.createDirectories()
        addonRoot.resolve("keel/$templateId").writeText("keel addon template")

        URLClassLoader(arrayOf(addonRoot.toUri().toURL()), null).use { addonClassLoader ->
            val resolver = PresetTemplateResolver(
                preset = "ddd-default",
                overrideDirs = emptyList(),
                addonTemplateClassLoaders = mapOf("sample-addon" to addonClassLoader),
            )

            assertEquals("keel addon template", resolver.resolve(templateId))
        }

        val presetResolver = PresetTemplateResolver("ddd-default", emptyList())
        assertTrue(presetResolver.resolve("design/command.kt.peb").contains("package {{ packageName }}"))

        assertTrue(
            javaClass.classLoader.getResources("cap4k").toList().isEmpty(),
            "classpath must not expose a cap4k/ resource prefix",
        )
    }
}
