package com.only4.keel.plugin.codeanalysis.compiler

import org.jetbrains.kotlin.compiler.plugin.AbstractCliOption
import org.jetbrains.kotlin.compiler.plugin.CliOption
import org.jetbrains.kotlin.compiler.plugin.CliOptionProcessingException
import org.jetbrains.kotlin.compiler.plugin.CommandLineProcessor
import org.jetbrains.kotlin.compiler.plugin.ExperimentalCompilerApi
import org.jetbrains.kotlin.config.CompilerConfiguration
import org.jetbrains.kotlin.config.CompilerConfigurationKey
import java.nio.file.Path

internal val STRUCTURAL_VERIFICATION_OUTPUT = CompilerConfigurationKey.create<Path>("Keel structural verification output")

/** Arguments to use with `-Xplugin=<keel-analyzer-compiler.jar>` on Kotlin 2.2.20. */
object StructuralVerificationCompilerPlugin {
    const val ID = "com.only4.keel.structural-verification"
    const val OUTPUT_OPTION = "output"

    /** The caller supplies a new file in an existing scratch directory outside the source workspace. */
    fun arguments(output: Path): List<String> =
        listOf("-P", "plugin:$ID:$OUTPUT_OPTION=${output.toAbsolutePath().normalize()}")
}

@OptIn(ExperimentalCompilerApi::class)
class StructuralVerificationCommandLineProcessor : CommandLineProcessor {
    override val pluginId: String = StructuralVerificationCompilerPlugin.ID

    override val pluginOptions: Collection<CliOption> = listOf(
        CliOption(
            optionName = StructuralVerificationCompilerPlugin.OUTPUT_OPTION,
            valueDescription = "<path>",
            description = "Export resolved source declarations to a new JSON file instead of running graph analysis",
            required = false,
            allowMultipleOccurrences = false,
        ),
    )

    override fun processOption(option: AbstractCliOption, value: String, configuration: CompilerConfiguration) {
        if (option.optionName != StructuralVerificationCompilerPlugin.OUTPUT_OPTION) {
            throw CliOptionProcessingException("Unknown structural verification option: ${option.optionName}")
        }
        if (value.isBlank()) {
            throw CliOptionProcessingException("Structural verification requires a non-blank output file path")
        }
        configuration.put(STRUCTURAL_VERIFICATION_OUTPUT, Path.of(value))
    }
}
