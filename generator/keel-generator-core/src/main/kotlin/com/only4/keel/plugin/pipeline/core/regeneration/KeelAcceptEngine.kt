package com.only4.keel.plugin.pipeline.core.regeneration

import com.only4.keel.model.loader.KeelModelLoader
import com.only4.keel.plugin.pipeline.api.ArtifactOutputKind
import com.only4.keel.plugin.pipeline.config.KeelConfigLoader
import com.only4.keel.plugin.pipeline.core.KeelRenderer
import java.io.PrintStream
import java.nio.file.Files

/**
 * `keel accept`：零冲突后以磁盘现状推进 lock。它是“我确认这份代码就是新的对齐点”。
 */
class KeelAcceptEngine(
    private val projectDir: java.nio.file.Path,
    private val pluginJars: List<java.nio.file.Path> = emptyList(),
    private val currentVersion: String,
    private val verbose: Boolean,
    private val out: PrintStream,
    private val err: PrintStream,
) {
    fun run(): Int {
        val loaded = KeelConfigLoader.load(projectDir)
        val lockPath = projectDir.resolve(loaded.config.regeneration.lockFile)
        val lock = KeelLockCodec.read(lockPath)
            ?: throw KeelPreconditionException("$lockPath: 期望 存在的 lock；实际 未找到")
        val model = KeelModelLoader.load(loaded.yamlTree, projectDir)
        val planned = KeelRenderer(projectDir).plan(loaded.config, pluginJars).renderedArtifacts
            .filter { artifact -> artifact.outputKind == ArtifactOutputKind.CHECKED_IN_SOURCE }
            .map { artifact -> artifact.outputPath }

        val scanPaths = (lock.outputs.map { output -> output.path } + planned).distinct().sorted()
        val conflicts = scanPaths.filter { path ->
            ConflictMarkerScanner.hasMarkers(projectDir.resolve(path))
        }
        if (conflicts.isNotEmpty()) {
            err.println("conflict markers found (${conflicts.size}):")
            conflicts.forEach { path -> err.println("  $path") }
            err.println("keel.lock unchanged")
            return 3
        }

        val outputs = planned
            .filter { path -> Files.isRegularFile(projectDir.resolve(path)) }
            .sorted()
            .map { path -> LockOutput(path, Digests.sha256File(projectDir.resolve(path))) }
        val configDigest = Digests.sha256(Files.readAllBytes(projectDir.resolve(KeelConfigLoader.FILE_NAME)))
        KeelLockCodec.write(
            lockPath,
            KeelLock(
                generatorCoordinate = KeelLockCodec.DEFAULT_GENERATOR_COORDINATE,
                generatorVersion = currentVersion,
                configFile = KeelConfigLoader.FILE_NAME,
                configDigest = configDigest,
                modelCommit = Git.headCommit(projectDir),
                modelDigest = Digests.canonicalModelDigest(model.canonicalYaml()),
                outputs = outputs,
                suppressed = lock.suppressed.sorted(),
            ),
        )
        if (verbose) {
            outputs.forEach { output -> out.println("accept ${output.path}") }
        }
        out.println("accepted ${outputs.size} outputs; wrote $lockPath")
        return 0
    }
}
