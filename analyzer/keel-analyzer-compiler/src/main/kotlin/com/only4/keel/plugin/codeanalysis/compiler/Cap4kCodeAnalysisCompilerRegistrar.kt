package com.only4.keel.plugin.codeanalysis.compiler

import org.jetbrains.kotlin.backend.common.extensions.IrGenerationExtension
import org.jetbrains.kotlin.compiler.plugin.CompilerPluginRegistrar
import org.jetbrains.kotlin.compiler.plugin.ExperimentalCompilerApi
import org.jetbrains.kotlin.config.CompilerConfiguration

@OptIn(ExperimentalCompilerApi::class)
class Cap4kCodeAnalysisCompilerRegistrar : CompilerPluginRegistrar() {
    override val supportsK2: Boolean = true

    override fun ExtensionStorage.registerExtensions(configuration: CompilerConfiguration) {
        val structuralOutput = configuration.get(STRUCTURAL_VERIFICATION_OUTPUT)
        if (structuralOutput != null) {
            IrGenerationExtension.registerExtension(StructuralVerificationIrExtension(structuralOutput))
        } else {
            IrGenerationExtension.registerExtension(Cap4kIrGenerationExtension())
        }
    }
}
