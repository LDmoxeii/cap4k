package com.only4.keel.plugin.pipeline.core.regeneration

import java.nio.file.Files
import java.nio.file.Path
import java.security.MessageDigest

object Digests {
    fun sha256(bytes: ByteArray): String =
        "sha256:" + MessageDigest.getInstance("SHA-256")
            .digest(bytes)
            .joinToString("") { byte -> "%02x".format(byte.toInt() and 0xff) }

    fun sha256(text: String): String = sha256(text.toByteArray(Charsets.UTF_8))

    fun sha256File(path: Path): String = sha256(Files.readAllBytes(path))

    fun canonicalModelDigest(canonicalYaml: String): String = sha256(canonicalYaml)
}

/** 再生成前置条件不满足：需要用户修复工作区、commit 或生成器安装。 */
class KeelPreconditionException(message: String) : RuntimeException(message)

/** 合并产生冲突或未受管路径占用。 */
class KeelConflictException(message: String) : RuntimeException(message)

object Git {
    fun run(projectDir: Path, vararg args: String): ProcessResult {
        val process = ProcessBuilder(listOf("git") + args)
            .directory(projectDir.toFile())
            .redirectErrorStream(true)
            .start()
        val output = process.inputStream.bufferedReader(Charsets.UTF_8).use { reader -> reader.readText() }
        val exit = process.waitFor()
        return ProcessResult(exit, output)
    }

    fun headCommit(projectDir: Path): String {
        val result = run(projectDir, "rev-parse", "HEAD")
        if (result.exitCode != 0) {
            throw KeelPreconditionException("$projectDir: 期望 解析 HEAD；实际 ${result.output.trim()}")
        }
        return result.output.trim()
    }

    fun commitExists(projectDir: Path, commit: String): Boolean =
        run(projectDir, "cat-file", "-e", "$commit^{commit}").exitCode == 0

    fun dirtyPaths(projectDir: Path, vararg paths: String): List<String> {
        val result = run(projectDir, "status", "--porcelain", "--", *paths)
        if (result.exitCode != 0) {
            throw KeelPreconditionException("$projectDir: 期望 读取 git 状态；实际 ${result.output.trim()}")
        }
        return result.output.lineSequence()
            .map { line -> line.trim() }
            .filter { line -> line.isNotEmpty() }
            .toList()
    }
}

data class ProcessResult(
    val exitCode: Int,
    val output: String,
)
