package com.only4.keel.plugin.pipeline.core.testing

import java.nio.file.Files
import java.nio.file.Path
import java.security.MessageDigest

/**
 * 产物树哈希：排序后的 `相对路径<TAB>sha256(内容)` 行（逐行 `\n`），再对 manifest 的 UTF-8 字节取 SHA-256。
 *
 * CLI、Gradle 与确定性测试共用这一份实现，避免各入口各写一套。
 */
object TreeHash {

    fun sha256(root: Path, writtenPaths: Collection<String>): String =
        sha256(manifest(root, writtenPaths).toByteArray(Charsets.UTF_8))

    fun manifest(root: Path, writtenPaths: Collection<String>): String {
        val rootDir = root.toAbsolutePath().normalize()
        val relativePaths = writtenPaths
            .map { writtenPath -> relativize(rootDir, writtenPath) }
            .distinct()
            .sorted()
        val lines = relativePaths.map { relativePath ->
            val file = rootDir.resolve(relativePath).normalize()
            require(file.startsWith(rootDir)) {
                "written path escapes the tree root: $relativePath"
            }
            require(Files.isRegularFile(file)) {
                "written path is missing or not a file: $relativePath"
            }
            "$relativePath\t${sha256(Files.readAllBytes(file))}"
        }
        return if (lines.isEmpty()) "" else lines.joinToString(separator = "\n", postfix = "\n")
    }

    private fun relativize(rootDir: Path, writtenPath: String): String {
        val path = Path.of(writtenPath)
        val relative = if (path.isAbsolute) {
            val normalized = path.normalize()
            require(normalized.startsWith(rootDir)) {
                "written path is outside the tree root: $writtenPath"
            }
            rootDir.relativize(normalized)
        } else {
            path.normalize()
        }
        return relative.toString().replace('\\', '/')
    }

    private fun sha256(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256")
            .digest(bytes)
            .joinToString("") { byte -> "%02x".format(byte.toInt() and 0xff) }
}
