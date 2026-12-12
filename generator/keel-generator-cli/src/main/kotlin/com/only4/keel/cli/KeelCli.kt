package com.only4.keel.cli

import com.only4.keel.model.loader.KeelModelLoader
import com.only4.keel.model.loader.ModelException
import com.only4.keel.plugin.pipeline.config.KeelConfigException
import com.only4.keel.plugin.pipeline.config.KeelConfigLoader
import com.only4.keel.plugin.pipeline.core.KeelRenderer
import com.only4.keel.plugin.pipeline.core.PipelineExtensionLoadException
import com.only4.keel.plugin.pipeline.core.regeneration.KeelAcceptEngine
import com.only4.keel.plugin.pipeline.core.regeneration.KeelConflictException
import com.only4.keel.plugin.pipeline.core.regeneration.KeelLockException
import com.only4.keel.plugin.pipeline.core.regeneration.KeelPreconditionException
import com.only4.keel.plugin.pipeline.core.regeneration.KeelUpdateEngine
import java.io.PrintStream
import java.nio.file.Files
import java.nio.file.Path

const val EXIT_SUCCESS = 0
const val EXIT_INTERNAL_ERROR = 1
const val EXIT_CONFIG_ERROR = 2
const val EXIT_CONFLICT = 3
const val EXIT_PRECONDITION = 4
const val EXIT_DRIFT = 5

private const val USAGE = """usage: keel new --project <dir> [--group <g>] [--artifact <a>] [--package <p>] [--name <n>]
       keel render --project <dir> [--out <dir>] [--plugin <jar>]... [--verbose]
       keel update --project <dir> [--plugin <jar>]... [--dry-run] [--verbose]
       keel accept --project <dir> [--plugin <jar>]... [--verbose]
       keel verify --project <dir> [--plugin <jar>]... [--verbose]
       keel observe --project <dir> --out <file>
       keel evidence --project <dir> --layer l0|l1|l2 [--element <id>] [--plugin <jar>] [--stdout]
       keel --version"""

internal class KeelUsageException(message: String) : RuntimeException(message)
private class KeelReleaseRequiredException(message: String) : RuntimeException(message)

fun runCli(args: Array<String>): Int = runCli(args, System.out, System.err)

fun runCli(args: Array<String>, out: PrintStream, err: PrintStream): Int =
    try {
        execute(args, out, err)
    } catch (failure: KeelConfigException) {
        err.println(failure.message)
        EXIT_CONFIG_ERROR
    } catch (failure: ModelException) {
        err.println(failure.message)
        EXIT_CONFIG_ERROR
    } catch (failure: PipelineExtensionLoadException) {
        err.println("[keel --plugin] ${failure.message}")
        EXIT_CONFIG_ERROR
    } catch (failure: KeelConflictException) {
        err.println(failure.message)
        EXIT_CONFLICT
    } catch (failure: KeelPreconditionException) {
        err.println(failure.message)
        EXIT_PRECONDITION
    } catch (failure: KeelReleaseRequiredException) {
        err.println(failure.message)
        EXIT_PRECONDITION
    } catch (failure: KeelLockException) {
        err.println(failure.message)
        EXIT_CONFIG_ERROR
    } catch (failure: KeelUsageException) {
        err.println("keel: ${failure.message}")
        err.println(USAGE)
        EXIT_CONFIG_ERROR
    } catch (failure: Throwable) {
        err.println("keel: internal error: ${failure.javaClass.simpleName}: ${failure.message}")
        if ("--verbose" in args) {
            failure.printStackTrace(err)
        }
        EXIT_INTERNAL_ERROR
    }

private fun execute(args: Array<String>, out: PrintStream, err: PrintStream): Int {
    if (args.isEmpty()) {
        err.println(USAGE)
        return EXIT_CONFIG_ERROR
    }
    when (val command = args.first()) {
        "--version" -> {
            out.println("keel ${KeelCliVersion.require()}")
            return EXIT_SUCCESS
        }

        "--help", "-h" -> {
            out.println(USAGE)
            return EXIT_SUCCESS
        }

        "new" -> {
            KeelCliVersion.require()
            return scaffold(args.drop(1), out)
        }
        "render" -> return render(args.drop(1), out)
        "update" -> return update(args.drop(1), out, err)
        "accept" -> return accept(args.drop(1), out, err)
        "verify" -> return verifyCommand(args.drop(1), KeelCliVersion.require(), out, err)
        "observe" -> {
            KeelCliVersion.require()
            return observeCommand(args.drop(1), out)
        }
        "evidence" -> {
            KeelCliVersion.require()
            return evidenceCommand(args.drop(1), out)
        }
        else -> {
            err.println("keel: unknown command: $command")
            err.println(USAGE)
            return EXIT_CONFIG_ERROR
        }
    }
}

private data class RegenerationArgs(
    val projectDir: Path,
    val pluginJars: List<Path>,
    val dryRun: Boolean,
    val verbose: Boolean,
)

private fun regenerationArgs(command: String, arguments: List<String>, allowDryRun: Boolean): RegenerationArgs {
    var projectArg: String? = null
    val pluginArgs = mutableListOf<String>()
    var dryRun = false
    var verbose = false
    var index = 0
    while (index < arguments.size) {
        val argument = arguments[index]
        fun value(): String {
            val next = arguments.getOrNull(index + 1)
            if (next == null || next.startsWith("--")) {
                throw KeelUsageException("$argument 缺少参数值")
            }
            index++
            return next
        }
        when (argument) {
            "--project" -> projectArg = value()
            "--plugin" -> pluginArgs += value()
            "--dry-run" -> if (allowDryRun) dryRun = true else throw KeelUsageException("unknown argument: $argument")
            "--verbose" -> verbose = true
            else -> throw KeelUsageException("unknown argument: $argument")
        }
        index++
    }
    val projectDir = Path.of(
        projectArg ?: throw KeelUsageException("$command 缺少 --project <dir>")
    ).toAbsolutePath().normalize()
    if (!Files.isDirectory(projectDir)) {
        throw KeelUsageException("--project 目录不存在: $projectDir")
    }
    val pluginJars = pluginArgs.map { value ->
        val jar = Path.of(value).toAbsolutePath().normalize()
        if (!Files.isRegularFile(jar)) {
            throw KeelUsageException("--plugin jar 不存在: $jar")
        }
        jar
    }
    return RegenerationArgs(projectDir, pluginJars, dryRun, verbose)
}

private fun update(arguments: List<String>, out: PrintStream, err: PrintStream): Int {
    val parsed = regenerationArgs("update", arguments, allowDryRun = true)
    return KeelUpdateEngine(
        projectDir = parsed.projectDir,
        pluginJars = parsed.pluginJars,
        currentVersion = KeelCliVersion.require(),
        dryRun = parsed.dryRun,
        verbose = parsed.verbose,
        out = out,
        err = err,
    ).run()
}

private fun accept(arguments: List<String>, out: PrintStream, err: PrintStream): Int {
    val parsed = regenerationArgs("accept", arguments, allowDryRun = false)
    return KeelAcceptEngine(
        projectDir = parsed.projectDir,
        pluginJars = parsed.pluginJars,
        currentVersion = KeelCliVersion.require(),
        verbose = parsed.verbose,
        out = out,
        err = err,
    ).run()
}

private fun render(arguments: List<String>, out: PrintStream): Int {
    var projectArg: String? = null
    var outArg: String? = null
    var verbose = false
    val pluginArgs = mutableListOf<String>()
    var index = 0
    while (index < arguments.size) {
        val argument = arguments[index]
        fun value(): String {
            val next = arguments.getOrNull(index + 1)
            if (next == null || next.startsWith("--")) {
                throw KeelUsageException("$argument 缺少参数值")
            }
            index++
            return next
        }
        when (argument) {
            "--project" -> projectArg = value()
            "--out" -> outArg = value()
            "--plugin" -> pluginArgs += value()
            "--verbose" -> verbose = true
            else -> throw KeelUsageException("unknown argument: $argument")
        }
        index++
    }

    val projectDir = Path.of(
        projectArg ?: throw KeelUsageException("render 缺少 --project <dir>")
    ).toAbsolutePath().normalize()
    if (!Files.isDirectory(projectDir)) {
        throw KeelUsageException("--project 目录不存在: $projectDir")
    }
    val outDir = outArg?.let { value -> Path.of(value).toAbsolutePath().normalize() } ?: projectDir
    val pluginJars = pluginArgs.map { value ->
        val jar = Path.of(value).toAbsolutePath().normalize()
        if (!Files.isRegularFile(jar)) {
            throw KeelUsageException("--plugin jar 不存在: $jar")
        }
        jar
    }

    val loaded = KeelConfigLoader.load(projectDir)
    KeelModelLoader.load(loaded.yamlTree, projectDir)

    Files.createDirectories(outDir)
    val result = KeelRenderer(projectDir).render(loaded.config, pluginJars, outDir)

    if (verbose) {
        result.planItems
            .map { item -> item.outputPath }
            .sorted()
            .forEach { path -> out.println("plan $path") }
    }
    out.println("rendered ${result.writtenPaths.size} artifacts into $outDir")
    return EXIT_SUCCESS
}

private object KeelCliVersion {
    private val manifestVersion: String?
        get() = KeelCliVersion::class.java.`package`.implementationVersion?.takeIf(String::isNotBlank)

    private val expectedVersion: String by lazy {
        KeelCliVersion::class.java.getResourceAsStream("/keel-cli-build.properties")?.use { input ->
            java.util.Properties().apply { load(input) }.getProperty("expectedVersion")
        }?.takeIf(String::isNotBlank) ?: "unknown"
    }

    fun require(): String = manifestVersion ?: throw KeelReleaseRequiredException(
        "keel: 当前运行位置不是发行版；期望版本 $expectedVersion。请先执行 installDist，并从发行版 bin/keel 启动。",
    )
}
