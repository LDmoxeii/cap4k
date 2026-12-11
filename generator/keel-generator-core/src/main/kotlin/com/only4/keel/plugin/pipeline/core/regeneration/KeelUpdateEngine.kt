package com.only4.keel.plugin.pipeline.core.regeneration

import com.only4.keel.model.loader.KeelModelLoader
import com.only4.keel.plugin.pipeline.api.ArtifactOwnership
import com.only4.keel.plugin.pipeline.api.ArtifactOutputKind
import com.only4.keel.plugin.pipeline.api.ProjectConfig
import com.only4.keel.plugin.pipeline.api.RenderedArtifact
import com.only4.keel.plugin.pipeline.config.KeelConfigLoader
import com.only4.keel.plugin.pipeline.core.KeelRenderer
import java.io.PrintStream
import java.nio.file.Files
import java.nio.file.Path

data class TheirsArtifact(
    val content: String,
    val ownership: ArtifactOwnership,
)

/**
 * `keel update`：预检、重放 Base、六类分类、三方合并、写盘、推进 lock。
 */
class KeelUpdateEngine(
    private val projectDir: Path,
    private val pluginJars: List<Path> = emptyList(),
    private val currentVersion: String,
    private val dryRun: Boolean,
    private val verbose: Boolean,
    private val out: PrintStream,
    private val err: PrintStream,
) {
    private val merger = ThreeWayMerger()
    private var generatedArtifacts: List<RenderedArtifact> = emptyList()

    fun run(): Int {
        val loaded = KeelConfigLoader.load(projectDir)
        val config = loaded.config
        val model = KeelModelLoader.load(loaded.yamlTree, projectDir)
        val modelDigest = Digests.canonicalModelDigest(model.canonicalYaml())
        val configDigest = Digests.sha256(Files.readAllBytes(projectDir.resolve(KeelConfigLoader.FILE_NAME)))
        val lockPath = projectDir.resolve(config.regeneration.lockFile)
        val lock = KeelLockCodec.read(lockPath)
        val theirs = renderTheirs(config)

        if (lock == null) {
            return adopt(config, theirs, modelDigest, configDigest, lockPath)
        }

        val dirty = Git.dirtyPaths(projectDir, KeelConfigLoader.FILE_NAME, "model", "codegen")
        if (dirty.isNotEmpty()) {
            throw KeelPreconditionException(
                "keel update: 期望 keel.yaml、model/、codegen/ 无未提交改动；实际\n" +
                    dirty.joinToString("\n") { line -> "  $line" },
            )
        }
        if (!Git.commitExists(projectDir, lock.modelCommit)) {
            throw KeelPreconditionException(
                "$lockPath: model.commit: 期望 存在的 commit；实际 未找到 ${lock.modelCommit}",
            )
        }
        val head = Git.headCommit(projectDir)
        if (lock.modelCommit == head &&
            lock.modelDigest == modelDigest &&
            lock.configDigest == configDigest &&
            lock.generatorVersion == currentVersion
        ) {
            return handleNoModelChange(lock, theirs, lockPath)
        }

        val baseOut = Files.createTempDirectory(projectDir.resolve("build").also { Files.createDirectories(it) }, "keel-theirs-base-")
        val base = try {
            BaselineRenderer(projectDir).render(
                commit = lock.modelCommit,
                generatorVersion = lock.generatorVersion,
                currentVersion = currentVersion,
                generatorHome = generatorHome(config),
                outDir = baseOut,
                extensionJars = pluginJars,
            )
        } finally {
            baseOut.toFile().deleteRecursively()
        }

        return applyRegeneration(config, lock, base, theirs, modelDigest, configDigest, lockPath)
    }

    private fun adopt(
        config: ProjectConfig,
        theirs: Map<String, TheirsArtifact>,
        modelDigest: String,
        configDigest: String,
        lockPath: Path,
    ): Int {
        val head = Git.headCommit(projectDir)
        val writes = mutableListOf<String>()
        val kept = mutableListOf<String>()
        theirs.toSortedMap().forEach { (path, artifact) ->
            val target = projectDir.resolve(path)
            if (Files.exists(target)) {
                kept += path
            } else {
                writes += path
                if (!dryRun) {
                    Files.createDirectories(target.parent)
                    Files.writeString(target, artifact.content)
                }
            }
        }
        if (!dryRun) {
            writeGeneratedArtifacts()
            val outputs = theirs.keys.sorted().filter { path -> Files.isRegularFile(projectDir.resolve(path)) }
                .map { path -> LockOutput(path, Digests.sha256File(projectDir.resolve(path))) }
            KeelLockCodec.write(
                lockPath,
                KeelLock(
                    generatorCoordinate = KeelLockCodec.DEFAULT_GENERATOR_COORDINATE,
                    generatorVersion = currentVersion,
                    configFile = KeelConfigLoader.FILE_NAME,
                    configDigest = configDigest,
                    modelCommit = head,
                    modelDigest = modelDigest,
                    outputs = outputs,
                    suppressed = emptyList(),
                ),
            )
        }
        if (verbose || dryRun) {
            writes.forEach { path -> out.println("create $path") }
            kept.forEach { path -> out.println("adopt $path") }
        }
        out.println(
            if (dryRun) "would adopt ${kept.size} existing and create ${writes.size} files"
            else "adopted ${kept.size} existing and created ${writes.size} files; wrote $lockPath",
        )
        return 0
    }

    /**
     * 模型没变也必须检查“用户删掉了受管文件”：把缺失路径记入 `suppressed`，
     * 否则下一次模型变化会把用户主动删除的文件重新造出来。
     */
    private fun handleNoModelChange(
        lock: KeelLock,
        theirs: Map<String, TheirsArtifact>,
        lockPath: Path,
    ): Int {
        val missing = lock.outputs.map { output -> output.path }
            .filter { path -> !Files.isRegularFile(projectDir.resolve(path)) }
        if (missing.isEmpty()) {
            out.println("no model change")
            return 0
        }
        val suppressed = (lock.suppressed + missing).distinct().sorted()
        val outputs = theirs.keys.sorted()
            .filter { path -> Files.isRegularFile(projectDir.resolve(path)) }
            .map { path -> LockOutput(path, Digests.sha256File(projectDir.resolve(path))) }
        if (!dryRun) {
            writeGeneratedArtifacts()
            KeelLockCodec.write(
                lockPath,
                lock.copy(outputs = outputs, suppressed = suppressed),
            )
        }
        missing.forEach { path -> out.println("suppress $path") }
        return 0
    }

    private fun applyRegeneration(
        config: ProjectConfig,
        lock: KeelLock,
        base: Map<String, String>,
        theirs: Map<String, TheirsArtifact>,
        modelDigest: String,
        configDigest: String,
        lockPath: Path,
    ): Int {
        val lockOutputs = lock.outputsByPath
        val suppressed = lock.suppressed.toMutableSet()
        val unmanaged = mutableListOf<String>()
        val ownedDrift = mutableListOf<String>()
        val retainedDeletions = mutableListOf<String>()
        val conflicts = mutableListOf<String>()
        val writes = mutableListOf<Pair<String, String>>()
        val deletes = mutableListOf<String>()
        val skipped = mutableListOf<String>()

        val staging = Files.createTempDirectory(projectDir.resolve("build").also { Files.createDirectories(it) }, "keel-merge-")
        try {
            // 删除集合只看 lock 记录过的路径：Base 是旧模型的全量渲染树，
            // 其中包含不进 lock 的 GENERATED_SOURCE，不能拿它判定“模板已移除”。
            for (path in lockOutputs.keys.minus(theirs.keys).sorted()) {
                val target = projectDir.resolve(path)
                if (!Files.isRegularFile(target)) {
                    continue
                }
                if (Digests.sha256File(target) == lockOutputs.getValue(path)) {
                    deletes += path
                } else {
                    retainedDeletions += path
                    err.println("keep $path (removed from model, but modified on disk)")
                }
            }

            for ((path, artifact) in theirs) {
                val baseContent = base[path]
                val target = projectDir.resolve(path)
                val exists = Files.isRegularFile(target)
                val diskSha = if (exists) Digests.sha256File(target) else null
                val diskNormalizedSha = if (exists) {
                    Digests.sha256(Files.readString(target, Charsets.UTF_8).replace("\r\n", "\n"))
                } else {
                    null
                }
                val recorded = lockOutputs[path]
                val baseSha = baseContent?.let(Digests::sha256)
                val theirsSha = Digests.sha256(artifact.content)

                if (!exists) {
                    // 用户主动删掉的受管文件不复活；其它情况按新增产物写出。
                    if (recorded != null || path in suppressed) {
                        suppressed += path
                    } else {
                        writes += path to artifact.content
                    }
                    continue
                }

                if (artifact.ownership == ArtifactOwnership.OWNED) {
                    when {
                        diskSha != recorded -> ownedDrift += path
                        // 生成结果与上次一致：没有需要同步的内容，保留磁盘现状，
                        // 否则收养后的第一次 update 会把纯投影文件整体改写一遍。
                        baseSha == theirsSha -> skipped += path
                        else -> writes += path to artifact.content
                    }
                    continue
                }

                when {
                    baseContent == null && recorded == null && diskNormalizedSha != theirsSha -> unmanaged += path
                    // 磁盘等于 Base：没有手改，直接换成本次生成结果。
                    diskNormalizedSha == baseSha -> writes += path to artifact.content
                    // 磁盘等于本次生成结果：已经对齐，不需要动。
                    diskNormalizedSha == theirsSha -> skipped += path
                    // Base 等于本次生成结果：生成内容没变，保留手改。
                    baseSha == theirsSha -> skipped += path
                    else -> {
                        val merged = merge(path, target, baseContent, artifact.content, staging)
                        writes += path to merged.content
                        if (merged.conflictBlocks > 0) {
                            conflicts += path
                        }
                    }
                }
            }
        } finally {
            staging.toFile().deleteRecursively()
        }

        if (verbose || dryRun) {
            writes.forEach { (path, _) -> out.println("write $path") }
            deletes.forEach { path -> out.println("delete $path") }
            skipped.forEach { path -> out.println("skip $path") }
            retainedDeletions.forEach { path -> out.println("keep $path") }
            suppressed.sorted().forEach { path -> out.println("suppress $path") }
        }
        if (dryRun) {
            out.println("would write ${writes.size}, delete ${deletes.size}, skip ${skipped.size}; lock unchanged")
            return 0
        }
        if (unmanaged.isNotEmpty()) {
            throw KeelConflictException(
                "UNMANAGED_PATH_OCCUPIED\n" + unmanaged.joinToString("\n") { path -> "  $path" },
            )
        }
        if (ownedDrift.isNotEmpty()) {
            throw KeelConflictException(
                "OWNED_FILE_DRIFT\n" + ownedDrift.joinToString("\n") { path -> "  $path" },
            )
        }

        deletes.forEach { path -> Files.deleteIfExists(projectDir.resolve(path)) }
        writes.forEach { (path, content) ->
            val target = projectDir.resolve(path)
            Files.createDirectories(target.parent)
            Files.writeString(target, content)
        }
        writeGeneratedArtifacts()

        if (conflicts.isNotEmpty()) {
            err.println("conflicts (${conflicts.size}):")
            conflicts.forEach { path -> err.println("  $path") }
            err.println("resolve conflict markers, then run keel accept; keel.lock unchanged")
            return 3
        }

        val head = Git.headCommit(projectDir)
        val outputs = theirs.keys.sorted()
            .filter { path -> Files.isRegularFile(projectDir.resolve(path)) }
            .map { path -> LockOutput(path, Digests.sha256File(projectDir.resolve(path))) }
        KeelLockCodec.write(
            lockPath,
            KeelLock(
                generatorCoordinate = KeelLockCodec.DEFAULT_GENERATOR_COORDINATE,
                generatorVersion = currentVersion,
                configFile = KeelConfigLoader.FILE_NAME,
                configDigest = configDigest,
                modelCommit = head,
                modelDigest = modelDigest,
                outputs = outputs,
                suppressed = suppressed.sorted(),
            ),
        )
        out.println(
            "updated ${writes.size} files, deleted ${deletes.size}, suppressed ${suppressed.size}; wrote $lockPath",
        )
        return 0
    }

    private fun merge(
        path: String,
        ours: Path,
        baseContent: String?,
        theirsContent: String,
        staging: Path,
    ): MergeResult {
        val safeName = path.replace('/', '_')
        val oursCopy = staging.resolve("$safeName.ours")
        val baseFile = staging.resolve("$safeName.base")
        val theirsFile = staging.resolve("$safeName.theirs")
        // 生成内容是 LF，工作区可能是 CRLF（Windows autocrlf）：三方统一成 LF 再合并，
        // 合并结果按磁盘原有换行还原，避免“每行都算改动”的整文件冲突。
        val oursText = Files.readString(ours, Charsets.UTF_8)
        val usesCrlf = oursText.contains("\r\n")
        Files.writeString(oursCopy, oursText.toLf())
        Files.writeString(baseFile, (baseContent ?: "").toLf())
        Files.writeString(theirsFile, theirsContent.toLf())
        val merged = merger.merge(oursCopy, baseFile, theirsFile)
        val content = if (usesCrlf) merged.content.replace("\r\n", "\n").replace("\n", "\r\n") else merged.content
        return MergeResult(content, merged.conflictBlocks)
    }

    private fun String.toLf(): String = replace("\r\n", "\n")

    private fun renderTheirs(config: ProjectConfig): Map<String, TheirsArtifact> {
        val result = KeelRenderer(projectDir).plan(config, pluginJars)
        generatedArtifacts = result.renderedArtifacts
            .filter { artifact -> artifact.outputKind != ArtifactOutputKind.CHECKED_IN_SOURCE }
        return result.renderedArtifacts
            .filter { artifact -> artifact.outputKind == ArtifactOutputKind.CHECKED_IN_SOURCE }
            .associate { artifact -> artifact.outputPath to TheirsArtifact(artifact.content, artifact.ownership) }
            .toSortedMap()
    }

    private fun writeGeneratedArtifacts() {
        generatedArtifacts.forEach { artifact ->
            val target = projectDir.resolve(artifact.outputPath)
            Files.createDirectories(target.parent)
            Files.writeString(target, artifact.content)
        }
    }

    private fun generatorHome(config: ProjectConfig): Path =
        config.regeneration.generatorHome?.let(Path::of)
            ?: Path.of(System.getProperty("user.home"), ".keel", "generators")
}
