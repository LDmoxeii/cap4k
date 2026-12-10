package com.only4.keel.cli

import com.only4.keel.model.loader.KeelModelLoader
import com.only4.keel.model.loader.ModelException
import com.only4.keel.plugin.pipeline.config.KeelConfigException
import com.only4.keel.plugin.pipeline.config.KeelConfigLoader
import com.only4.keel.plugin.pipeline.core.KeelRenderer
import com.only4.keel.plugin.pipeline.core.PipelineExtensionLoadException
import java.io.PrintStream
import java.nio.file.Files
import java.nio.file.Path

const val EXIT_SUCCESS = 0
const val EXIT_INTERNAL_ERROR = 1
const val EXIT_CONFIG_ERROR = 2

private const val USAGE = """usage: keel render --project <dir> [--out <dir>] [--plugin <jar>]... [--verbose]
       keel --version"""

private class KeelUsageException(message: String) : RuntimeException(message)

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
            out.println("keel ${KeelCliVersion.value}")
            return EXIT_SUCCESS
        }

        "--help", "-h" -> {
            out.println(USAGE)
            return EXIT_SUCCESS
        }

        "render" -> return render(args.drop(1), out)
        else -> {
            err.println("keel: unknown command: $command")
            err.println(USAGE)
            return EXIT_CONFIG_ERROR
        }
    }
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
    val value: String = KeelCliVersion::class.java.`package`.implementationVersion
        ?.takeIf { it.isNotBlank() }
        ?: "development"
}
