package com.only4.keel.plugin.pipeline.core.regeneration

import com.only4.keel.plugin.pipeline.config.KeelConfigLoader
import com.only4.keel.plugin.pipeline.core.KeelRenderer
import java.nio.file.Files
import java.nio.file.Path

/**
 * Base 重放：取 lock 时的模型 commit 与 lock 时的生成器版本，重新渲染到临时目录。
 *
 * 历史输入来自 `git archive`（字节保真）；生成器版本等于当前版本时直接用当前进程，
 * 否则调用 `<generatorHome>/<version>/bin/keel`。
 */
class BaselineRenderer(
    private val projectDir: Path,
) {
    fun render(
        commit: String,
        generatorVersion: String,
        currentVersion: String,
        generatorHome: Path,
        outDir: Path,
        extensionJars: List<Path> = emptyList(),
    ): Map<String, String> {
        if (!Git.commitExists(projectDir, commit)) {
            throw KeelPreconditionException(
                "$projectDir/keel.lock: model.commit: 期望 存在的 commit；实际 未找到 $commit",
            )
        }
        val buildDir = projectDir.resolve("build")
        Files.createDirectories(buildDir)
        val workspace = Files.createTempDirectory(buildDir, "keel-base-")
        try {
            extractCommit(commit, workspace)
            Files.createDirectories(outDir)
            if (generatorVersion == currentVersion) {
                val loaded = KeelConfigLoader.load(workspace)
                KeelRenderer(workspace).render(loaded.config, extensionJars, outDir)
            } else {
                invokeStoredGenerator(generatorVersion, generatorHome, workspace, outDir)
            }
            return readTree(outDir)
        } finally {
            workspace.toFile().deleteRecursively()
        }
    }

    private fun extractCommit(commit: String, workspace: Path) {
        val archive = workspace.resolveSibling("${workspace.fileName}.tar")
        try {
            val archiveResult = Git.run(
                projectDir,
                "archive",
                "--format=tar",
                "--output",
                archive.toString(),
                commit,
                "keel.yaml",
                "model",
                "codegen",
            )
            if (archiveResult.exitCode != 0) {
                // 没有 codegen/ 的提交也要能重放。
                val withoutCodegen = Git.run(
                    projectDir,
                    "archive",
                    "--format=tar",
                    "--output",
                    archive.toString(),
                    commit,
                    "keel.yaml",
                    "model",
                )
                if (withoutCodegen.exitCode != 0) {
                    throw KeelPreconditionException(
                        "keel.lock: model.commit: 期望 可导出 $commit 的 keel.yaml 与 model/；实际 ${withoutCodegen.output.trim()}",
                    )
                }
            }
            val tarProcess = ProcessBuilder("tar", "-xf", archive.toString(), "-C", workspace.toString())
                .redirectErrorStream(true)
                .start()
            val output = tarProcess.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            if (tarProcess.waitFor() != 0) {
                throw KeelPreconditionException("keel.lock: 期望 解包 $commit；实际 $output")
            }
        } finally {
            Files.deleteIfExists(archive)
        }
    }

    private fun invokeStoredGenerator(version: String, generatorHome: Path, workspace: Path, outDir: Path) {
        val windows = System.getProperty("os.name").lowercase().contains("win")
        val executable = generatorHome.resolve(version).resolve("bin").resolve(if (windows) "keel.bat" else "keel")
        if (!Files.isRegularFile(executable)) {
            throw KeelPreconditionException(
                "keel.lock: generator.version: 期望 已安装生成器 $version；实际 未找到 $executable。" +
                    "把该版本的 installDist 解压到 ${generatorHome.resolve(version)}",
            )
        }
        val command = if (windows) {
            listOf("cmd", "/c", executable.toString(), "render", "--project", workspace.toString(), "--out", outDir.toString())
        } else {
            listOf(executable.toString(), "render", "--project", workspace.toString(), "--out", outDir.toString())
        }
        val process = ProcessBuilder(command).redirectErrorStream(true).start()
        val output = process.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        if (process.waitFor() != 0) {
            throw KeelPreconditionException(
                "keel.lock: generator.version: 期望 生成器 $version 可渲染 Base；实际 $output",
            )
        }
    }

    private fun readTree(root: Path): Map<String, String> {
        if (!Files.isDirectory(root)) {
            return emptyMap()
        }
        val stream = Files.walk(root)
        val files = try {
            stream.filter { path -> Files.isRegularFile(path) }.toList()
        } finally {
            stream.close()
        }
        return files.associate { path ->
            root.relativize(path).toString().replace('\\', '/') to
                Files.readString(path, Charsets.UTF_8)
        }.toSortedMap()
    }
}
