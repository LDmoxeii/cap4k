package com.only4.keel.model.loader

import java.nio.file.Path

/**
 * 直接给定模型目录与 include pattern，供测试与 C3 CLI 使用。
 */
data class ModelPaths(
    val dir: Path,
    val include: List<String>,
)
