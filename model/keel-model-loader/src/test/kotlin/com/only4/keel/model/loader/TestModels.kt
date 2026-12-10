package com.only4.keel.model.loader

import com.fasterxml.jackson.databind.JsonNode
import com.fasterxml.jackson.databind.ObjectMapper
import com.fasterxml.jackson.dataformat.yaml.YAMLFactory
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.assertThrows
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.Paths

internal object TestModels {

    val examplesDir: Path =
        Paths.get(System.getProperty("keel.examples.dir") ?: error("缺少 system property keel.examples.dir"))

    val slices: List<String> = listOf(
        "_shared.model.yaml",
        "website-customer.model.yaml",
        "website-demand.model.yaml",
        "website-demand.api.model.yaml",
    )

    fun loadExamples(include: List<String> = slices): KeelModel =
        KeelModelLoader.load(ModelPaths(examplesDir, include))

    fun loadDir(dir: Path): KeelModel =
        KeelModelLoader.load(ModelPaths(dir, listOf("*.model.yaml")))

    fun write(dir: Path, name: String, content: String): Path {
        val path = dir.resolve(name)
        Files.createDirectories(dir)
        Files.writeString(path, content.trimIndent() + "\n")
        return path
    }

    fun assertModelError(
        code: ErrorCode,
        file: String,
        path: String,
        block: () -> Unit,
    ): ModelException {
        val error = assertThrows<ModelException> { block() }
        assertEquals(code, error.code, "错误码不匹配：${error.message}")
        assertEquals(file, error.file, "来源文件不匹配：${error.message}")
        assertEquals(path, error.path, "键路径不匹配：${error.message}")
        return error
    }

    private val yamlMapper = ObjectMapper(YAMLFactory())

    fun parseYaml(text: String): JsonNode = yamlMapper.readTree(text)
}
