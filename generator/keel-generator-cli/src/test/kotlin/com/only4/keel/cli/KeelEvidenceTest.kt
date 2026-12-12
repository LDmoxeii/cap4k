package com.only4.keel.cli

import com.fasterxml.jackson.databind.ObjectMapper
import com.only4.keel.plugin.pipeline.config.KeelConfigLoader
import com.only4.keel.plugin.pipeline.core.KeelRenderer
import com.only4.keel.plugin.pipeline.core.regeneration.KeelLock
import com.only4.keel.plugin.pipeline.core.regeneration.KeelLockCodec
import com.only4.keel.plugin.pipeline.core.regeneration.LockOutput
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.ByteArrayOutputStream
import java.io.PrintStream
import java.nio.file.Files
import java.nio.file.Path

class KeelEvidenceTest {
    @Test
    fun l2ReportsOnlyLockedArtifactsOwnedByTheExactModelElement(@TempDir project: Path) {
        CliTestSupport.copyParityFixture(project)
        Files.writeString(
            project.resolve("model/order-submit-extra.model.yaml"),
            """
            operations:
              SubmitOrderExtra:
                kind: command
                context: order.submit
                input:
                  orderId: { type: long, required: true }
            """.trimIndent(),
        )
        val config = KeelConfigLoader.load(project).config
        val plan = KeelRenderer(project).plan(config)
        val paths = plan.planItems.map { it.outputPath }
        val submitPath = paths.single { it.endsWith("/SubmitOrderCmd.kt") }
        val otherPath = paths.single { it.endsWith("/SubmitOrderExtraCmd.kt") }
        val unlockedPath = paths.single { it.endsWith("/FindOrderQryHandler.kt") }
        val stalePath = submitPath.replace("/SubmitOrderCmd.kt", "/OldSubmitOrderCmd.kt")
        KeelLockCodec.write(
            project.resolve(config.regeneration.lockFile),
            KeelLock(
                KeelLockCodec.DEFAULT_GENERATOR_COORDINATE, "test", "keel.yaml", "config", "commit", "model",
                (paths - unlockedPath + stalePath).map { LockOutput(it, "digest") },
                emptyList(),
            ),
        )

        fun l2(id: String): List<String> {
            val output = ByteArrayOutputStream()
            PrintStream(output, true, Charsets.UTF_8).use { stream ->
                assertEquals(0, evidenceCommand(
                    listOf("--project", project.toString(), "--layer", "l2", "--element", id, "--stdout"),
                    stream,
                ))
            }
            assertTrue(output.size() <= 8192)
            return ObjectMapper().readTree(output.toByteArray()).get("generatedPaths").map { it.asText() }
        }

        assertEquals(listOf(submitPath), l2("operations.SubmitOrder"))
        assertEquals(listOf(otherPath), l2("operations.SubmitOrderExtra"))
        assertEquals(listOf(paths.single { it.endsWith("/FindOrderQry.kt") }), l2("operations.FindOrder"))
    }
}
