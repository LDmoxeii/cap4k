package com.only4.keel.plugin.codeanalysis.compiler

import com.fasterxml.jackson.databind.ObjectMapper
import org.jetbrains.kotlin.cli.common.ExitCode
import org.jetbrains.kotlin.cli.jvm.K2JVMCompiler
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.ByteArrayOutputStream
import java.io.PrintStream
import java.nio.file.Path
import kotlin.io.path.createDirectories
import kotlin.io.path.exists
import kotlin.io.path.invariantSeparatorsPathString
import kotlin.io.path.readText
import kotlin.io.path.writeText

class StructuralVerificationCompilerTest {
    @TempDir
    private lateinit var temporary: Path

    @Test
    fun `compiler plugin exports resolved source signatures without modifying the project`() {
        val project = temporary.resolve("source project")
        val sourceDir = project.resolve("src/main/kotlin").createDirectories()
        val sample = sourceDir.resolve("Sample.kt")
        val target = sourceDir.resolve("Target.kt")
        val otherTarget = sourceDir.resolve("OtherTarget.kt")
        val source = """
            package verification.model

            import verification.link.Target as Linked

            open class Parent {
                open val inherited: Int = 0
                open fun inheritedCall() = 0
            }

            data class Sample(val links: List<Linked?>?) : Parent() {
                constructor(link: Linked) : this(listOf(link))
                val computed: verification.other.Target? get() = null
                val delegated: String by lazy { "text" }
                fun lookup(value: Linked? = null): Linked? = value
                fun lookup(value: String): Linked? = null
                fun <T : Linked> generic(value: T): T = value
                class Nested
            }

            enum class Status { Ready, Done }
            fun Linked?.extension(vararg values: Linked): List<Linked> = values.toList()
        """.trimIndent()
        sample.writeText(source)
        val targetSource = "package verification.link\nopen class Target"
        target.writeText(targetSource)
        val otherTargetSource = "package verification.other\nclass Target"
        otherTarget.writeText(otherTargetSource)
        val scratch = temporary.resolve("compiler scratch").createDirectories()
        val export = scratch.resolve("structural.json")

        val (exit, messages) = compile(scratch.resolve("classes"), export, sample, target, otherTarget)
        assertEquals(ExitCode.OK, exit, messages)
        val snapshot = ObjectMapper().readTree(export.toFile()).get("declarations").toList()
        val declarations = snapshot.groupBy { it.get("fqName").asText() }
        fun declaration(name: String) = declarations.getValue("verification.model.$name").single()

        val sampleRecord = declaration("Sample")
        assertEquals("class", sampleRecord.get("kind").asText())
        assertEquals(listOf("verification.model.Parent"), sampleRecord.get("supertypes").map { it.asText() })
        val links = declaration("Sample.links")
        val nullableLinks = "kotlin.collections.List<verification.link.Target?>?"
        assertEquals("property", links.get("kind").asText())
        assertEquals(nullableLinks, links.get("type").asText())
        assertEquals(nullableLinks, links.get("backingFieldType").asText())
        assertEquals(sample.invariantSeparatorsPathString, links.get("sourceFile").asText())
        assertEquals(10, links.get("sourceLine").asInt())
        val computed = declaration("Sample.computed")
        assertEquals("verification.other.Target?", computed.get("type").asText())
        assertFalse(computed.has("backingFieldType"))
        assertFalse(declaration("Sample.delegated").has("backingFieldType"))

        val constructors = declarations.getValue("verification.model.Sample.<init>").associateBy { it.get("primary").asBoolean() }
        assertEquals(nullableLinks, constructors.getValue(true).get("parameters").single().get("type").asText())
        assertEquals("verification.link.Target", constructors.getValue(false).get("parameters").single().get("type").asText())
        val methods = declarations.getValue("verification.model.Sample.lookup")
        assertEquals(2, methods.size)
        assertEquals(listOf("verification.link.Target?", "kotlin.String"), methods.map {
            it.get("parameters").single().get("type").asText()
        })
        assertEquals(listOf(true, false), methods.map { it.get("parameters").single().get("hasDefault").asBoolean() })
        assertEquals(setOf("verification.link.Target?"), methods.map { it.get("type").asText() }.toSet())
        assertEquals("verification.link.Target", declaration("Sample.generic")
            .get("typeParameters").single().get("bounds").single().asText())
        assertEquals("class", declaration("Sample.Nested").get("kind").asText())
        assertEquals("enum-entry", declaration("Status.Ready").get("kind").asText())
        val extensionParameters = declaration("extension").get("parameters")
        assertEquals("ExtensionReceiver", extensionParameters[0].get("kind").asText())
        assertEquals("verification.link.Target?", extensionParameters[0].get("type").asText())
        assertEquals("verification.link.Target", extensionParameters[1].get("varargElementType").asText())
        listOf("inherited", "inheritedCall", "component1", "copy", "<get-links>").forEach {
            assertFalse("verification.model.Sample.$it" in declarations)
        }

        val repeated = scratch.resolve("repeated.json")
        val (repeatedExit, repeatedMessages) = compile(scratch.resolve("classes2"), repeated, otherTarget, target, sample)
        assertEquals(ExitCode.OK, repeatedExit, repeatedMessages)
        assertEquals(export.readText(), repeated.readText())
        assertEquals(source, sample.readText())
        assertEquals(targetSource, target.readText())
        assertEquals(otherTargetSource, otherTarget.readText())
        assertFalse(project.resolve("build").exists(), "legacy analysis must not run in structural mode")
    }

    @Test
    fun `structural export does not overwrite an existing file`() {
        val source = temporary.resolve("Source.kt").apply { writeText("class Source") }
        val output = temporary.resolve("existing.json").apply { writeText("original content") }

        val (exit, _) = compile(temporary.resolve("classes"), output, source)

        assertNotEquals(ExitCode.OK, exit)
        assertEquals("original content", output.readText())
    }

    private fun compile(destination: Path, output: Path, vararg sources: Path): Pair<ExitCode, String> {
        val plugin = System.getProperty("keel.test.compiler.jar")
        val stdlib = Path.of(Unit::class.java.protectionDomain.codeSource.location.toURI())
        val args = listOf("-no-stdlib", "-no-reflect", "-classpath", stdlib.toString(), "-d", destination.toString(),
            "-Xplugin=$plugin") + StructuralVerificationCompilerPlugin.arguments(output) + sources.map(Path::toString)
        val messages = ByteArrayOutputStream()
        val exit = PrintStream(messages).use { K2JVMCompiler().exec(it, *args.toTypedArray()) }
        return exit to messages.toString(Charsets.UTF_8)
    }
}
