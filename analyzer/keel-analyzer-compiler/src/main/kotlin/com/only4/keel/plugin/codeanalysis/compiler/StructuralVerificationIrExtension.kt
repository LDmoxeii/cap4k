@file:OptIn(org.jetbrains.kotlin.ir.symbols.UnsafeDuringIrConstructionAPI::class)

package com.only4.keel.plugin.codeanalysis.compiler

import org.jetbrains.kotlin.backend.common.extensions.IrGenerationExtension
import org.jetbrains.kotlin.backend.common.extensions.IrPluginContext
import org.jetbrains.kotlin.ir.declarations.IrClass
import org.jetbrains.kotlin.ir.declarations.IrConstructor
import org.jetbrains.kotlin.ir.declarations.IrDeclaration
import org.jetbrains.kotlin.ir.declarations.IrDeclarationOrigin
import org.jetbrains.kotlin.ir.declarations.IrDeclarationWithName
import org.jetbrains.kotlin.ir.declarations.IrDeclarationWithVisibility
import org.jetbrains.kotlin.ir.declarations.IrEnumEntry
import org.jetbrains.kotlin.ir.declarations.IrField
import org.jetbrains.kotlin.ir.declarations.IrFile
import org.jetbrains.kotlin.ir.declarations.IrFunction
import org.jetbrains.kotlin.ir.declarations.IrModuleFragment
import org.jetbrains.kotlin.ir.declarations.IrParameterKind
import org.jetbrains.kotlin.ir.declarations.IrProperty
import org.jetbrains.kotlin.ir.declarations.IrSimpleFunction
import org.jetbrains.kotlin.ir.declarations.IrTypeParameter
import org.jetbrains.kotlin.ir.types.IrDynamicType
import org.jetbrains.kotlin.ir.types.IrErrorType
import org.jetbrains.kotlin.ir.types.IrSimpleType
import org.jetbrains.kotlin.ir.types.IrStarProjection
import org.jetbrains.kotlin.ir.types.IrType
import org.jetbrains.kotlin.ir.types.IrTypeProjection
import org.jetbrains.kotlin.ir.types.SimpleTypeNullability
import org.jetbrains.kotlin.ir.util.fqNameWhenAvailable
import org.jetbrains.kotlin.types.Variance
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardOpenOption.CREATE_NEW
import java.nio.file.StandardOpenOption.WRITE
import kotlin.io.path.invariantSeparatorsPathString

internal class StructuralVerificationIrExtension(private val output: Path) : IrGenerationExtension {
    override fun generate(moduleFragment: IrModuleFragment, pluginContext: IrPluginContext) {
        val snapshot = moduleFragment.files.flatMap { file ->
            buildList {
                val sourceFile = Path.of(file.fileEntry.name).toAbsolutePath().normalize().invariantSeparatorsPathString
                file.declarations.forEach { collect(it, file, sourceFile, null, null) }
            }
        }.sortedWith(compareBy({ it["fqName"] as String }, { it["kind"] as String },
            { it["sourceFile"] as String }, { it["sourceLine"] as Int }))
        val json = buildString { appendJson(mapOf("declarations" to snapshot)) }
        Files.writeString(output, json, CREATE_NEW, WRITE)
    }

    // Visit declaration containers only, never local declarations or executable function bodies.
    private fun MutableList<Map<String, Any?>>.collect(
        declaration: IrDeclaration,
        file: IrFile,
        sourceFile: String,
        owner: String?,
        ownerLine: Int?,
    ) {
        if (declaration.origin != IrDeclarationOrigin.DEFINED || declaration !is IrDeclarationWithName) return
        val kind = when (declaration) {
            is IrClass -> "class"
            is IrEnumEntry -> "enum-entry"
            is IrProperty -> if (declaration.isFakeOverride) return else "property"
            is IrField -> if (declaration.correspondingPropertySymbol != null) return else "field"
            is IrConstructor -> "constructor"
            is IrSimpleFunction -> {
                if (declaration.isFakeOverride || declaration.correspondingPropertySymbol != null) return
                "function"
            }
            else -> return
        }
        val name = declaration.name.asString()
        val fqName = listOfNotNull((owner ?: file.packageFqName.asString()).takeIf(String::isNotEmpty), name)
            .joinToString(".")
        val sourceLine = declaration.startOffset.takeIf { it >= 0 }
            ?.let(file.fileEntry::getLineNumber)?.takeIf { it >= 0 }?.plus(1)
            ?: checkNotNull(ownerLine) { "Missing source position for $fqName in $sourceFile" }
        add(buildMap {
            put("kind", kind)
            put("name", name)
            put("fqName", fqName)
            put("owner", owner)
            put("sourceFile", sourceFile)
            put("sourceLine", sourceLine)
            if (declaration is IrDeclarationWithVisibility) put("visibility", declaration.visibility.name)
            when (declaration) {
                is IrClass -> {
                    put("classKind", declaration.kind.name.lowercase())
                    put("modality", declaration.modality.name.lowercase())
                    put("supertypes", declaration.superTypes.map(IrType::structureType).sorted())
                    put("typeParameters", declaration.typeParameters.map(IrTypeParameter::structureTypeParameter))
                }
                is IrProperty -> {
                    val getter = declaration.getter
                    val type = getter?.returnType ?: checkNotNull(declaration.backingField) {
                        "Missing property type for $fqName in $sourceFile"
                    }.type
                    put("type", type.structureType())
                    put("mutable", declaration.isVar)
                    put("modality", declaration.modality.name.lowercase())
                    put("parameters", getter?.structureParameters().orEmpty())
                    put("typeParameters", getter?.typeParameters.orEmpty().map(IrTypeParameter::structureTypeParameter))
                    declaration.setter?.let { put("setterVisibility", it.visibility.name) }
                    // A delegate's storage type is not the declared property's value type.
                    if (!declaration.isDelegated) {
                        declaration.backingField?.let { put("backingFieldType", it.type.structureType()) }
                    }
                }
                is IrField -> {
                    put("type", declaration.type.structureType())
                    put("mutable", !declaration.isFinal)
                }
                is IrFunction -> {
                    put("type", declaration.returnType.structureType())
                    put("parameters", declaration.structureParameters())
                    put("typeParameters", declaration.typeParameters.map(IrTypeParameter::structureTypeParameter))
                    if (declaration is IrConstructor) put("primary", declaration.isPrimary)
                    if (declaration is IrSimpleFunction) {
                        put("modality", declaration.modality.name.lowercase())
                        put("suspend", declaration.isSuspend)
                    }
                }
            }
        })
        if (declaration is IrClass) {
            declaration.declarations.forEach { collect(it, file, sourceFile, fqName, sourceLine) }
        }
    }
}

private fun IrFunction.structureParameters(): List<Map<String, Any?>> = parameters
    .filter { it.kind != IrParameterKind.DispatchReceiver }
    .map { parameter ->
        buildMap {
            put("kind", parameter.kind.name)
            if (parameter.kind != IrParameterKind.ExtensionReceiver) put("name", parameter.name.asString())
            put("type", parameter.type.structureType())
            parameter.varargElementType?.let { put("varargElementType", it.structureType()) }
            put("hasDefault", parameter.defaultValue != null)
        }
    }

private fun IrTypeParameter.structureTypeParameter(): Map<String, Any> = mapOf(
    "name" to name.asString(),
    "variance" to variance.name.lowercase(),
    "reified" to isReified,
    "bounds" to superTypes.map(IrType::structureType).sorted(),
)

private fun IrType.structureType(): String = when (this) {
    is IrSimpleType -> buildString {
        val declaration = classifier.owner
        append(when (declaration) {
            is IrClass -> declaration.fqNameWhenAvailable?.asString()
                // An inferred anonymous object type has no source-level qualified name.
                ?: declaration.name.asString()
            is IrTypeParameter -> declaration.name.asString()
            else -> error("Unexpected IR type classifier: $declaration")
        })
        if (arguments.isNotEmpty()) {
            append(arguments.joinToString(",", "<", ">") { argument ->
                when (argument) {
                    is IrStarProjection -> "*"
                    is IrTypeProjection -> {
                        val prefix = when (argument.variance) {
                            Variance.INVARIANT -> ""
                            Variance.IN_VARIANCE -> "in "
                            Variance.OUT_VARIANCE -> "out "
                        }
                        prefix + argument.type.structureType()
                    }
                }
            })
        }
        when (nullability) {
            SimpleTypeNullability.MARKED_NULLABLE -> append('?')
            SimpleTypeNullability.DEFINITELY_NOT_NULL -> if (declaration is IrTypeParameter) append(" & kotlin.Any")
            SimpleTypeNullability.NOT_SPECIFIED -> Unit
        }
    }
    is IrDynamicType -> "dynamic"
    is IrErrorType -> error("Cannot export unresolved IR type: $this")
}

private fun StringBuilder.appendJson(value: Any?) {
    when (value) {
        null, is Boolean, is Int -> append(value)
        is String -> {
            append('"')
            for (character in value) {
                when (character) {
                    '"' -> append("\\\"")
                    '\\' -> append("\\\\")
                    in '\u0000'..'\u001f' -> append("\\u").append(character.code.toString(16).padStart(4, '0'))
                    else -> append(character)
                }
            }
            append('"')
        }
        is Map<*, *> -> {
            append('{')
            value.entries.forEachIndexed { index, entry ->
                if (index != 0) append(',')
                appendJson(entry.key)
                append(':')
                appendJson(entry.value)
            }
            append('}')
        }
        is List<*> -> {
            append('[')
            value.forEachIndexed { index, element ->
                if (index != 0) append(',')
                appendJson(element)
            }
            append(']')
        }
        else -> error("Unsupported structural JSON value: $value")
    }
}
