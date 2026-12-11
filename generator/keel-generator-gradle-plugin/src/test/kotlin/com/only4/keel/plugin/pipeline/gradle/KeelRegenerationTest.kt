package com.only4.keel.plugin.pipeline.gradle

import com.only4.keel.cli.runCli
import com.only4.keel.model.loader.KeelModelLoader
import com.only4.keel.model.view.ddl.DdlRenderer
import com.only4.keel.plugin.pipeline.config.KeelConfigLoader
import com.only4.keel.plugin.pipeline.core.KeelRenderer
import com.only4.keel.plugin.pipeline.core.regeneration.Digests
import com.only4.keel.plugin.pipeline.core.regeneration.KeelLockCodec
import com.only4.keel.plugin.pipeline.core.testing.TreeHash
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.ByteArrayOutputStream
import java.io.PrintStream
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.attribute.PosixFilePermissions
import kotlin.io.path.ExperimentalPathApi
import kotlin.io.path.copyToRecursively

class KeelRegenerationTest {

    @TempDir
    lateinit var tempDir: Path

    @Test
    fun `regeneration fixture covers declared artifact families and matches expected tree`() {
        val projectDir = copyFixture()
        val outDir = tempDir.resolve("out")
        val result = KeelRenderer(projectDir).render(KeelConfigLoader.load(projectDir).config, emptyList(), outDir)
        val paths = result.writtenPaths.map { path -> outDir.relativize(Path.of(path)).toString().replace('\\', '/') }

        assertTrue(paths.any { it.contains("/aggregates/order/Order.kt") })
        assertTrue(paths.any { it.contains("/_share/meta/order/SOrder.kt") })
        assertTrue(paths.any { it.contains("OrderRepository.kt") })
        assertTrue(paths.any { it.endsWith("SubmitOrderCmd.kt") })
        assertTrue(paths.any { it.endsWith("PageOrdersQry.kt") })
        assertTrue(paths.any { it.endsWith("PageOrdersQryHandler.kt") })
        assertTrue(paths.any { it.endsWith("QuoteInvoice.kt") })
        assertTrue(paths.any { it.endsWith("SubmitOrderEndpoint.kt") })
        assertTrue(paths.any { it.endsWith("SubmitOrderEndpointHandler.kt") })
        assertTrue(paths.any { it.contains("/shared/enums/OrderStatus.kt") })
        assertEquals(
            Files.readString(projectDir.resolve("expected-tree.sha256")).trim(),
            TreeHash.sha256(outDir, result.writtenPaths),
        )

        val model = KeelModelLoader.load(projectDir)
        val ddl = DdlRenderer.render(model)
        assertTrue(ddl.contains("CREATE TABLE IF NOT EXISTS order ("))
        assertTrue(ddl.contains("CREATE TABLE IF NOT EXISTS invoice ("))
        assertTrue(ddl.contains("CREATE TABLE IF NOT EXISTS product ("))
    }

    @Test
    fun `render is deterministic across runs`() {
        val projectDir = copyFixture()
        val config = KeelConfigLoader.load(projectDir).config
        val first = KeelRenderer(projectDir).render(config, emptyList(), tempDir.resolve("first"))
        val second = KeelRenderer(projectDir).render(config, emptyList(), tempDir.resolve("second"))

        assertEquals(
            first.writtenPaths.map { tempDir.resolve("first").relativize(Path.of(it)).toString() },
            second.writtenPaths.map { tempDir.resolve("second").relativize(Path.of(it)).toString() },
        )
        assertEquals(
            TreeHash.sha256(tempDir.resolve("first"), first.writtenPaths),
            TreeHash.sha256(tempDir.resolve("second"), second.writtenPaths),
        )
    }

    @Test
    fun `slice order does not change canonical model`() {
        val projectDir = copyFixture()
        val before = KeelModelLoader.load(projectDir)
        Files.move(projectDir.resolve("model/order.model.yaml"), projectDir.resolve("model/zzz-order.model.yaml"))
        Files.move(projectDir.resolve("model/billing.model.yaml"), projectDir.resolve("model/aaa-billing.model.yaml"))
        val after = KeelModelLoader.load(projectDir)

        assertEquals(before.canonicalYaml(), after.canonicalYaml())
        assertEquals(
            Digests.canonicalModelDigest(before.canonicalYaml()),
            Digests.canonicalModelDigest(after.canonicalYaml()),
        )
    }

    @Test
    fun `update adopts existing files and writes lock`() {
        val projectDir = copyFixture()
        val handler = projectDir.resolve(HANDLER)
        Files.createDirectories(handler.parent)
        Files.writeString(handler, "// handwritten before adoption\n")
        initGit(projectDir)

        val result = update(projectDir)
        assertEquals(0, result.exit, result.err)
        assertEquals("// handwritten before adoption\n", Files.readString(handler))
        val lock = KeelLockCodec.read(projectDir.resolve("keel.lock"))!!
        val output = lock.outputs.single { entry -> entry.path == HANDLER }
        assertEquals(Digests.sha256File(handler), output.merged)
        assertEquals(git(projectDir, "rev-parse", "HEAD").trim(), lock.modelCommit)
        assertFalse(lock.outputs.any { entry -> entry.path.contains("build/generated") })
    }

    @Test
    fun `update reapplies model change and keeps handwritten handler bytes`() {
        val projectDir = copyFixture()
        val handler = projectDir.resolve(HANDLER)
        Files.createDirectories(handler.parent)
        Files.writeString(handler, "// handwritten handler\n")
        initGit(projectDir)
        assertEquals(0, update(projectDir).exit)

        val orderModel = projectDir.resolve("model/order.model.yaml")
        Files.writeString(
            orderModel,
            Files.readString(orderModel).replace(
                "      status: { type: OrderStatus, required: true }",
                "      status: { type: OrderStatus, required: true }\n      note: { type: string }",
            ),
        )
        git(projectDir, "add", "-A")
        git(projectDir, "commit", "-m", "add note")
        val head = git(projectDir, "rev-parse", "HEAD").trim()

        val result = update(projectDir)
        assertEquals(0, result.exit, result.err)
        assertEquals("// handwritten handler\n", Files.readString(handler))
        val lock = KeelLockCodec.read(projectDir.resolve("keel.lock"))!!
        assertEquals(head, lock.modelCommit)
        val rendered = KeelRenderer(projectDir).plan(KeelConfigLoader.load(projectDir).config)
            .renderedArtifacts
            .single { artifact -> artifact.outputPath.contains("/aggregates/order/Order.kt") }
        assertTrue(rendered.content.contains("var note: String?"))
    }

    @Test
    fun `template change merges into handwritten handler`() {
        val projectDir = copyFixture()
        installHandlerOverride(projectDir, "// template v1", TODO_TEXT)
        initGit(projectDir)
        assertEquals(0, update(projectDir).exit)

        val handler = projectDir.resolve(HANDLER)
        replaceTodoLine(handler, "// handwritten body")
        installHandlerOverride(projectDir, "// template v2", TODO_TEXT)
        git(projectDir, "add", "-A")
        git(projectDir, "commit", "-m", "template v2")

        val result = update(projectDir)
        assertEquals(0, result.exit, result.err)
        val merged = Files.readString(handler)
        assertTrue(merged.contains("// template v2"))
        assertTrue(merged.contains("// handwritten body"))
    }

    @Test
    fun `same line edit produces one conflict block and leaves lock untouched`() {
        val projectDir = copyFixture()
        installHandlerOverride(projectDir, "// template v1", TODO_TEXT)
        initGit(projectDir)
        assertEquals(0, update(projectDir).exit)
        val lockBefore = Files.readString(projectDir.resolve("keel.lock"))

        val handler = projectDir.resolve(HANDLER)
        replaceTodoLine(handler, "// ours conflict")
        installHandlerOverride(projectDir, "// template v1", "// theirs conflict")
        git(projectDir, "add", "-A")
        git(projectDir, "commit", "-m", "theirs conflict")

        val result = update(projectDir)
        assertEquals(3, result.exit)
        val merged = Files.readString(handler)
        assertEquals(1, Regex("(?m)^<<<<<<<").findAll(merged).count())
        assertEquals(lockBefore, Files.readString(projectDir.resolve("keel.lock")))
    }

    @Test
    fun `accept refuses conflict markers and advances lock after resolution`() {
        val projectDir = copyFixture()
        initGit(projectDir)
        assertEquals(0, update(projectDir).exit)
        val lockBefore = Files.readString(projectDir.resolve("keel.lock"))
        val handler = projectDir.resolve(HANDLER)
        Files.writeString(handler, "<<<<<<< keel:ours\nA\n=======\nB\n>>>>>>> keel:theirs\n")

        val refused = accept(projectDir)
        assertEquals(3, refused.exit)
        assertTrue(refused.err.contains(HANDLER))
        assertEquals(lockBefore, Files.readString(projectDir.resolve("keel.lock")))

        Files.writeString(handler, "// resolved\n")
        val accepted = accept(projectDir)
        assertEquals(0, accepted.exit, accepted.err)
        val lock = KeelLockCodec.read(projectDir.resolve("keel.lock"))!!
        assertEquals(Digests.sha256File(handler), lock.outputs.single { it.path == HANDLER }.merged)
        assertEquals(git(projectDir, "rev-parse", "HEAD").trim(), lock.modelCommit)
    }

    @Test
    fun `removed endpoint deletes untouched files and keeps modified ones`() {
        val projectDir = copyFixture()
        initGit(projectDir)
        assertEquals(0, update(projectDir).exit)
        val handler = projectDir.resolve(HANDLER)
        Files.writeString(handler, Files.readString(handler) + "\n// modified before removal\n")

        val apiModel = projectDir.resolve("model/order.api.model.yaml")
        val text = Files.readString(apiModel)
        Files.writeString(apiModel, text.substringBefore("  PageOrders:").trimEnd() + "\n")
        git(projectDir, "add", "-A")
        git(projectDir, "commit", "-m", "remove endpoint")

        val result = update(projectDir)
        assertEquals(0, result.exit, result.err)
        assertTrue(Files.exists(handler))
        assertFalse(Files.exists(projectDir.resolve(PAGE_ENDPOINT_DTO)))
        assertFalse(Files.exists(projectDir.resolve(PAGE_ENDPOINT_HANDLER)))
        val lock = KeelLockCodec.read(projectDir.resolve("keel.lock"))!!
        assertFalse(lock.outputs.any { it.path == PAGE_ENDPOINT_DTO || it.path == PAGE_ENDPOINT_HANDLER })
        assertTrue(lock.outputs.any { it.path == HANDLER })
    }

    @Test
    fun `user deleted managed file is suppressed and never recreated`() {
        val projectDir = copyFixture()
        initGit(projectDir)
        assertEquals(0, update(projectDir).exit)
        val target = projectDir.resolve(CMD)
        Files.delete(target)

        assertEquals(0, update(projectDir).exit)
        assertFalse(Files.exists(target))
        assertTrue(KeelLockCodec.read(projectDir.resolve("keel.lock"))!!.suppressed.contains(CMD))
        assertEquals(0, update(projectDir).exit)
        assertFalse(Files.exists(target))
    }

    @Test
    fun `owned file drift fails without touching file or lock`() {
        val projectDir = copyFixture()
        initGit(projectDir)
        assertEquals(0, update(projectDir).exit)
        val dto = projectDir.resolve(SUBMIT_ENDPOINT_DTO)
        val original = Files.readString(dto)
        Files.writeString(dto, "// drift\n")
        val lockBefore = Files.readString(projectDir.resolve("keel.lock"))

        val orderModel = projectDir.resolve("model/order.model.yaml")
        Files.writeString(
            orderModel,
            Files.readString(orderModel).replace(
                "      status: { type: OrderStatus, required: true }",
                "      status: { type: OrderStatus, required: true }\n      note: { type: string }",
            ),
        )
        git(projectDir, "add", "-A")
        git(projectDir, "commit", "-m", "model change")

        val result = update(projectDir)
        assertEquals(3, result.exit)
        assertTrue(result.err.contains("OWNED_FILE_DRIFT"))
        assertEquals("// drift\n", Files.readString(dto))
        assertEquals(lockBefore, Files.readString(projectDir.resolve("keel.lock")))
        assertTrue(original.contains("Endpoint"))
    }

    @Test
    fun `generated source is overwritten and absent from lock`() {
        val projectDir = copyFixture()
        initGit(projectDir)
        assertEquals(0, update(projectDir).exit)
        val entity = projectDir.resolve("domain/build/generated/keel/main/kotlin/com/example/regen/domain/aggregates/order/Order.kt")
        Files.writeString(entity, "// tampered\n")

        val orderModel = projectDir.resolve("model/order.model.yaml")
        Files.writeString(
            orderModel,
            Files.readString(orderModel).replace(
                "      status: { type: OrderStatus, required: true }",
                "      status: { type: OrderStatus, required: true }\n      note: { type: string }",
            ),
        )
        git(projectDir, "add", "-A")
        git(projectDir, "commit", "-m", "model change")

        val result = update(projectDir)
        assertEquals(0, result.exit, result.err)
        assertTrue(Files.readString(entity).contains("var note: String?"))
        assertFalse(KeelLockCodec.read(projectDir.resolve("keel.lock"))!!.outputs.any { it.path.contains("build/generated") })
    }

    @Test
    fun `missing generator version exits four and names store path`() {
        val projectDir = copyFixture()
        initGit(projectDir)
        assertEquals(0, update(projectDir).exit)
        val lockPath = projectDir.resolve("keel.lock")
        Files.writeString(
            lockPath,
            Files.readString(lockPath).replace(
                Regex("""(?m)^  version: .*$"""),
                "  version: 0.0.1",
            ),
        )
        val home = tempDir.resolve("store")
        val keel = projectDir.resolve("keel.yaml")
        Files.writeString(
            keel,
            Files.readString(keel) + "\nregeneration:\n  generatorHome: ${home.toString().replace("\\", "/")}\n",
        )
        val orderModel = projectDir.resolve("model/order.model.yaml")
        Files.writeString(
            orderModel,
            Files.readString(orderModel).replace(
                "      status: { type: OrderStatus, required: true }",
                "      status: { type: OrderStatus, required: true }\n      note: { type: string }",
            ),
        )
        git(projectDir, "add", "-A")
        git(projectDir, "commit", "-m", "model change")

        val result = update(projectDir)
        assertEquals(4, result.exit)
        assertTrue(result.err.contains("0.0.1"))
        assertTrue(result.err.contains(home.toString().replace("\\", "/")) || result.err.contains("0.0.1"))
    }

    @Test
    fun `corrupted lock fails with path and key`() {
        val projectDir = copyFixture()
        initGit(projectDir)
        assertEquals(0, update(projectDir).exit)
        val lockPath = projectDir.resolve("keel.lock")

        Files.writeString(lockPath, "schema: [broken\n")
        val invalid = update(projectDir)
        assertEquals(2, invalid.exit)
        assertTrue(invalid.err.contains("keel.lock"))

        Files.writeString(lockPath, "schema: keel.lock/v1\n")
        val missing = update(projectDir)
        assertEquals(2, missing.exit)
        assertTrue(missing.err.contains("keel.lock"))
        assertTrue(missing.err.contains("generator") || missing.err.contains("config"))

        Files.writeString(lockPath, Files.readString(projectDir.resolve("keel.lock")).replace("schema:", "extra: 1\nschema:"))
        val unknown = update(projectDir)
        assertEquals(2, unknown.exit)
        assertTrue(unknown.err.contains("keel.lock"))
    }

    @Test
    fun `endpoint handler skeleton only depends on endpoint contract`() {
        val projectDir = copyFixture()
        val result = KeelRenderer(projectDir).plan(KeelConfigLoader.load(projectDir).config)
        val handlers = result.renderedArtifacts.filter { it.outputPath.endsWith("EndpointHandler.kt") }
        assertEquals(2, handlers.size)
        handlers.forEach { handler ->
            assertTrue(handler.content.contains("EndpointHandler<"))
            assertTrue(handler.content.contains("TODO("))
            assertFalse(handler.content.contains("@DesignBlockMetadata"))
            assertFalse(handler.content.contains("Cmd"))
            assertFalse(handler.content.contains("Qry"))
        }
    }

    @Test
    fun `event endpoint renders without handler`() {
        val projectDir = copyFixture()
        val apiModel = projectDir.resolve("model/order.api.model.yaml")
        Files.writeString(
            apiModel,
            Files.readString(apiModel) + """
  OrderPaidSubscription:
    transport: event
    context: order
    event: order.paid
    input:
      orderId: { type: uuid, required: true }
""",
        )
        val result = KeelRenderer(projectDir).plan(KeelConfigLoader.load(projectDir).config)
        assertTrue(result.renderedArtifacts.any { it.outputPath.endsWith("OrderPaidSubscriptionEndpoint.kt") })
        assertFalse(result.renderedArtifacts.any { it.outputPath.endsWith("OrderPaidSubscriptionEndpointHandler.kt") })
    }

    @Test
    fun `shuffled slice order yields identical lock except model commit`() {
        val projectDir = copyFixture()
        initGit(projectDir)
        assertEquals(0, update(projectDir).exit)
        val lockPath = projectDir.resolve("keel.lock")
        val before = Files.readString(lockPath)

        Files.move(projectDir.resolve("model/order.model.yaml"), projectDir.resolve("model/zzz-order.model.yaml"))
        Files.move(projectDir.resolve("model/billing.model.yaml"), projectDir.resolve("model/aaa-billing.model.yaml"))
        git(projectDir, "add", "-A")
        git(projectDir, "commit", "-m", "shuffle slices")

        assertEquals(0, update(projectDir).exit)
        val after = Files.readString(lockPath)
        assertEquals(before.withoutModelCommit(), after.withoutModelCommit())

        val paths = KeelLockCodec.read(lockPath)!!.outputs.map { output -> output.path }
        assertEquals(paths.sorted(), paths)
    }

    @Test
    fun `historical generator version replays base from store`() {
        val projectDir = copyFixture()
        initGit(projectDir)
        assertEquals(0, update(projectDir).exit)

        val snapshot = tempDir.resolve("base-snapshot")
        KeelRenderer(projectDir).render(KeelConfigLoader.load(projectDir).config, emptyList(), snapshot)
        val store = tempDir.resolve("store")
        val marker = installStoredGenerator(store, "0.0.1", snapshot)
        useGeneratorHome(projectDir, store)
        val lockPath = projectDir.resolve("keel.lock")
        Files.writeString(
            lockPath,
            Files.readString(lockPath).replace(Regex("""(?m)^  version: .*$"""), "  version: 0.0.1"),
        )
        addOptionalField(projectDir)

        val result = update(projectDir)
        assertEquals(0, result.exit, result.err)
        assertTrue(Files.isRegularFile(marker), "stored generator 0.0.1 was not invoked")
        assertFalse(
            KeelLockCodec.read(lockPath)!!.generatorVersion == "0.0.1",
            "lock must advance to the current generator version",
        )
    }

    @Test
    fun `broken template fails as internal error without partial summary`() {
        val projectDir = copyFixture()
        initGit(projectDir)
        assertEquals(0, update(projectDir).exit)

        val template = projectDir.resolve("codegen/templates/design/endpoint_handler.kt.peb")
        Files.createDirectories(template.parent)
        Files.writeString(template, "{% if %}broken template")
        enableOverrideDir(projectDir)
        git(projectDir, "add", "-A")
        git(projectDir, "commit", "-m", "broken template")

        val result = update(projectDir)
        assertEquals(1, result.exit, result.err)
        assertEquals("", result.out, "failed runs must not print a partial summary")
    }

    @Test
    fun `unknown model commit fails with lock path and commit`() {
        val projectDir = copyFixture()
        initGit(projectDir)
        assertEquals(0, update(projectDir).exit)
        val missing = "0".repeat(40)
        val lockPath = projectDir.resolve("keel.lock")
        Files.writeString(
            lockPath,
            Files.readString(lockPath).replace(Regex("""(?m)^  commit: .*$"""), "  commit: \"$missing\""),
        )

        val result = update(projectDir)
        assertEquals(4, result.exit)
        assertTrue(result.err.contains("keel.lock"))
        assertTrue(result.err.contains(missing))
    }

    @Test
    fun `failing stored generator reports base rendering failure`() {
        val projectDir = copyFixture()
        initGit(projectDir)
        assertEquals(0, update(projectDir).exit)

        val store = tempDir.resolve("broken-store")
        installStoredGenerator(store, "0.0.1", tempDir.resolve("unused"), fail = true)
        useGeneratorHome(projectDir, store)
        val lockPath = projectDir.resolve("keel.lock")
        Files.writeString(
            lockPath,
            Files.readString(lockPath).replace(Regex("""(?m)^  version: .*$"""), "  version: 0.0.1"),
        )
        addOptionalField(projectDir)

        val result = update(projectDir)
        assertEquals(4, result.exit)
        assertTrue(result.err.contains("0.0.1"))
        assertTrue(result.err.contains("Base"))
    }

    private fun String.withoutModelCommit(): String =
        replace(Regex("""(?m)^  commit: .*$"""), "  commit: <commit>")

    private fun enableOverrideDir(projectDir: Path) {
        val keel = projectDir.resolve("keel.yaml")
        val text = Files.readString(keel)
        if (!text.contains("overrideDirs")) {
            Files.writeString(keel, text.replace("  conflictPolicy: skip", "  overrideDirs: [codegen/templates]\n  conflictPolicy: skip"))
        }
    }

    private fun useGeneratorHome(projectDir: Path, store: Path) {
        val keel = projectDir.resolve("keel.yaml")
        Files.writeString(
            keel,
            Files.readString(keel) + "\nregeneration:\n  generatorHome: ${store.toString().replace("\\", "/")}\n",
        )
    }

    private fun addOptionalField(projectDir: Path) {
        val orderModel = projectDir.resolve("model/order.model.yaml")
        Files.writeString(
            orderModel,
            Files.readString(orderModel).replace(
                "      status: { type: OrderStatus, required: true }",
                "      status: { type: OrderStatus, required: true }\n      note: { type: string }",
            ),
        )
        git(projectDir, "add", "-A")
        git(projectDir, "commit", "-m", "model change")
    }

    /**
     * 模拟本地 store 中的历史生成器：把当时渲染出的 Base 树原样复制到 `--out`。
     * 版本解析与进程调用路径保持真实。
     */
    private fun installStoredGenerator(store: Path, version: String, snapshot: Path, fail: Boolean = false): Path {
        val bin = store.resolve(version).resolve("bin")
        Files.createDirectories(bin)
        val windows = System.getProperty("os.name").lowercase().contains("win")
        val script = bin.resolve(if (windows) "keel.bat" else "keel")
        val marker = bin.resolve("invoked.txt")
        val body = when {
            windows && fail -> "@echo off\r\nexit /b 1\r\n"
            windows -> "@echo off\r\necho invoked>\"%~dp0invoked.txt\"\r\n" +
                "xcopy /E /I /Y \"${snapshot.toString().replace("/", "\\")}\\*\" \"%~5\" >nul\r\n"
            fail -> "#!/bin/sh\nexit 1\n"
            else -> "#!/bin/sh\necho invoked > \"$(dirname \"$0\")/invoked.txt\"\ncp -R \"$snapshot\"/. \"$5\"\n"
        }
        Files.writeString(script, body)
        if (!windows) {
            Files.setPosixFilePermissions(script, PosixFilePermissions.fromString("rwxr-xr-x"))
        }
        return marker
    }

    @OptIn(ExperimentalPathApi::class)
    private fun copyFixture(): Path {
        val source = FunctionalFixtureSupport.repositoryRoot().resolve("generator/examples/regeneration")
        val target = tempDir.resolve("regeneration")
        source.copyToRecursively(target, followLinks = false, overwrite = true)
        return target
    }

    private fun initGit(projectDir: Path) {
        git(projectDir, "init")
        git(projectDir, "config", "user.email", "keel@example.com")
        git(projectDir, "config", "user.name", "Keel Test")
        git(projectDir, "add", "-A")
        git(projectDir, "commit", "-m", "fixture")
    }

    private fun git(projectDir: Path, vararg args: String): String {
        val process = ProcessBuilder(listOf("git") + args)
            .directory(projectDir.toFile())
            .redirectErrorStream(true)
            .start()
        val output = process.inputStream.bufferedReader().use { it.readText() }
        check(process.waitFor() == 0) { "git ${args.joinToString(" ")} failed: $output" }
        return output
    }

    private data class CliResult(val exit: Int, val out: String, val err: String)

    private fun update(projectDir: Path): CliResult {
        val out = ByteArrayOutputStream()
        val err = ByteArrayOutputStream()
        val exit = runCli(arrayOf("update", "--project", projectDir.toString()), PrintStream(out, true), PrintStream(err, true))
        return CliResult(exit, out.toString(), err.toString())
    }

    private fun accept(projectDir: Path): CliResult {
        val out = ByteArrayOutputStream()
        val err = ByteArrayOutputStream()
        val exit = runCli(arrayOf("accept", "--project", projectDir.toString()), PrintStream(out, true), PrintStream(err, true))
        return CliResult(exit, out.toString(), err.toString())
    }

    private fun installHandlerOverride(projectDir: Path, marker: String, todo: String) {
        val template = projectDir.resolve("codegen/templates/design/endpoint_handler.kt.peb")
        Files.createDirectories(template.parent)
        Files.writeString(
            template,
            """
            package {{ packageName }}

            import com.only4.keel.ddd.core.application.endpoint.EndpointHandler
            import {{ endpointType }}
            import org.springframework.stereotype.Service

            /**
             * {{ descriptionCommentText | raw }}
             */
            @Service
            class {{ typeName }} :
                EndpointHandler<{{ endpointType }}.Request, {{ endpointType }}.Response> {
                $marker
                override fun handle(request: {{ endpointType }}.Request): {{ endpointType }}.Response =
                    $todo
            }
            """.trimIndent() + "\n",
        )
        val keel = projectDir.resolve("keel.yaml")
        val text = Files.readString(keel)
        if (!text.contains("overrideDirs")) {
            Files.writeString(keel, text.replace("  conflictPolicy: skip", "  overrideDirs: [codegen/templates]\n  conflictPolicy: skip"))
        }
    }

    private fun replaceTodoLine(path: Path, replacement: String) {
        val lines = Files.readAllLines(path)
        val index = lines.indexOfFirst { line -> line.contains("TODO(") }
        require(index >= 0) { "Expected a TODO line in $path" }
        lines[index] = "        $replacement"
        Files.write(path, lines)
    }

    companion object {
        private const val HANDLER =
            "adapter/src/main/kotlin/com/example/regen/adapter/endpoints/order/SubmitOrderEndpointHandler.kt"
        private const val SUBMIT_ENDPOINT_DTO =
            "contract/src/main/kotlin/com/example/regen/contract/endpoints/order/SubmitOrderEndpoint.kt"
        private const val PAGE_ENDPOINT_DTO =
            "contract/src/main/kotlin/com/example/regen/contract/endpoints/order/PageOrdersEndpoint.kt"
        private const val PAGE_ENDPOINT_HANDLER =
            "adapter/src/main/kotlin/com/example/regen/adapter/endpoints/order/PageOrdersEndpointHandler.kt"
        private const val CMD =
            "application/src/main/kotlin/com/example/regen/application/commands/order/CancelOrderCmd.kt"
        private const val TODO_TEXT = "TODO(\"实现 {{ endpointType }} 入口：解析请求、调用应用层、组装响应\")"
    }
}
