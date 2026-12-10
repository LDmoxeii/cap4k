package com.only4.keel.plugin.pipeline.config

import com.fasterxml.jackson.databind.JsonNode
import com.only4.keel.plugin.pipeline.api.ProjectConfig
import java.nio.file.Path

/**
 * 一次读取产生的 `keel.yaml` 结果：同一棵 YAML 树既供配置构造使用，也交给 `keel-model-loader`
 * 解释 `model:` 段，避免同一文件被读取两遍。
 */
class KeelProjectConfig(
    val projectDir: Path,
    val config: ProjectConfig,
    val yamlTree: JsonNode,
)
