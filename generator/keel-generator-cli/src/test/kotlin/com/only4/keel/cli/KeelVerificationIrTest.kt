package com.only4.keel.cli

import com.only4.keel.plugin.pipeline.api.ArtifactOwnership
import com.only4.keel.plugin.pipeline.api.ConflictPolicy
import com.only4.keel.plugin.pipeline.api.RenderedArtifact
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.ByteArrayOutputStream
import java.io.PrintStream
import java.nio.file.Files
import java.nio.file.Path

class KeelVerificationIrTest {
    @TempDir
    lateinit var project: Path

    @Test
    fun `verify compares resolved nullable reference types and leaves handwritten members untouched`() {
        fun write(relative: String, content: String) {
            val file = project.resolve(relative)
            Files.createDirectories(file.parent)
            Files.writeString(file, content.trimIndent() + "\n")
        }
        for (relative in listOf(
            "gradlew", "gradlew.bat", "gradle/wrapper/gradle-wrapper.jar", "gradle/wrapper/gradle-wrapper.properties",
        )) {
            val file = project.resolve(relative)
            Files.createDirectories(file.parent)
            checkNotNull(javaClass.getResourceAsStream("/archetypes/minimal/$relative")).use { Files.copy(it, file) }
        }
        write(
            "settings.gradle.kts",
            """
                pluginManagement { repositories { gradlePluginPortal(); mavenCentral() } }
                dependencyResolutionManagement { repositories { mavenCentral() } }
                rootProject.name = "verify-fixture"
            """,
        )
        write("build.gradle.kts", """plugins { kotlin("jvm") version "2.2.20" }""")
        write("src/main/kotlin/same/One.kt", "package same\nclass Reference")
        write("src/main/kotlin/other/Two.kt", "package other\nclass Reference")
        val artifactPath = "src/main/kotlin/model/Example.kt"
        write(
            artifactPath,
            """
                package model
                import other.Reference
                class Example(private val dependency: String) {
                    val value: List<Reference?>? = null
                    fun customBusinessSignature(): Reference? = null
                }
            """,
        )
        val expected = RenderedArtifact(
            artifactPath,
            """
                package model
                import same.Reference
                class Example {
                    val value: List<Reference>? = null
                }
            """.trimIndent(),
            ConflictPolicy.SKIP,
            ownership = ArtifactOwnership.SHARED,
        )
        val diagnostics = ByteArrayOutputStream()
        val before = Files.readString(project.resolve(artifactPath))
        val drift = PrintStream(diagnostics).use { err ->
            compareVerificationIr(project, mapOf(artifactPath to expected), false, err)
        }
        assertEquals(
            listOf(
                VerificationDrift(
                    artifactPath, 4, "type-mismatch",
                    "kotlin.collections.List<same.Reference>?", "kotlin.collections.List<other.Reference?>?",
                ),
            ),
            drift,
            diagnostics.toString(),
        )
        val aligned = expected.copy(
            content = expected.content.replace("import same.Reference", "import other.Reference")
                .replace("List<Reference>", "List<Reference?>"),
        )
        PrintStream(diagnostics).use { err ->
            assertEquals(emptyList<VerificationDrift>(), compareVerificationIr(project, mapOf(artifactPath to aligned), false, err))
        }
        assertEquals(before, Files.readString(project.resolve(artifactPath)))
        assertEquals(false, Files.exists(project.resolve("build")))
        assertEquals(false, Files.exists(project.resolve(".gradle")))
    }
}
