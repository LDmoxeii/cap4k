package com.only4.keel.plugin.pipeline.gradle

import org.gradle.testkit.runner.GradleRunner
import org.gradle.testkit.runner.TaskOutcome
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Files
import java.nio.file.Path

/**
 * A15：http 与 rpc 入口各生成一个可编译的 EndpointHandler 骨架，
 * 且骨架不感知 operation。
 */
class EndpointHandlerCompileFunctionalTest {

    @TempDir
    lateinit var projectDir: Path

    @Test
    fun `http and rpc handlers compile and stay operation agnostic`() {
        FunctionalFixtureSupport.copyCompileFixture(projectDir, "endpoint-handler-compile-sample")

        val build = runner("keelGenerate", ":contract:compileKotlin", ":adapter:compileKotlin").build()

        assertEquals(TaskOutcome.SUCCESS, build.task(":keelGenerate")?.outcome, build.output)
        assertEquals(TaskOutcome.SUCCESS, build.task(":contract:compileKotlin")?.outcome, build.output)
        assertEquals(TaskOutcome.SUCCESS, build.task(":adapter:compileKotlin")?.outcome, build.output)

        listOf(HTTP_HANDLER, RPC_HANDLER).forEach { relativePath ->
            val path = projectDir.resolve(relativePath)
            assertTrue(Files.isRegularFile(path), "missing generated handler: $relativePath")
            val content = Files.readString(path)
            assertTrue(content.contains("EndpointHandler<"), content)
            assertTrue(content.contains("TODO("), content)
            assertFalse(content.contains("@DesignBlockMetadata"), content)
            assertFalse(content.contains("Cmd"), content)
            assertFalse(content.contains("Qry"), content)
        }
    }

    private fun runner(vararg arguments: String): GradleRunner = GradleRunner.create()
        .withProjectDir(projectDir.toFile())
        .withTestKitDir(gradleUserHome().toFile())
        .withArguments(
            *arguments,
            "-Pcap4k.local.path=${FunctionalFixtureSupport.repositoryRoot()}",
            "--stacktrace",
            "--no-configuration-cache",
        )

    private fun gradleUserHome(): Path {
        val configured = System.getenv("GRADLE_USER_HOME")
        return if (configured.isNullOrBlank()) {
            Path.of(System.getProperty("user.home"), ".gradle")
        } else {
            Path.of(configured)
        }
    }

    companion object {
        private const val HTTP_HANDLER =
            "adapter/src/main/kotlin/com/acme/handler/adapter/endpoints/booking/CreateBookingEndpointHandler.kt"
        private const val RPC_HANDLER =
            "adapter/src/main/kotlin/com/acme/handler/adapter/endpoints/booking/GetBookingEndpointHandler.kt"
    }
}
